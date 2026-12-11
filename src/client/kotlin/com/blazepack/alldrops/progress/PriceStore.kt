package com.blazepack.alldrops.progress

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.core.SafeFiles
import com.google.gson.Gson
import com.google.gson.JsonObject
import net.fabricmc.loader.api.FabricLoader
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** What the price feed is doing, for the GUI. */
sealed interface PriceStatus {
    data object Idle : PriceStatus
    data object Refreshing : PriceStatus
    data class Updated(val at: Long, val sources: List<String>) : PriceStatus
    data class Failed(val at: Long, val reason: String) : PriceStatus
}

/**
 * Live SkyBlock prices (Hypixel Bazaar + Coflnet AH fallback), cached locally.
 *
 * Each source fails independently: a Bazaar outage no longer skips the Coflnet pass, HTTP
 * errors and non-JSON bodies are reported instead of thrown away, and one bad cache value
 * cannot discard the whole cache. The last result is exposed as [status].
 */
object PriceStore {
    private val gson = Gson()
    private val prices = ConcurrentHashMap<String, Double>()
    private val cachePath = FabricLoader.getInstance().configDir.resolve("alldrops/prices.json")
    private val refreshing = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "alldrops-prices").apply { isDaemon = true }
    }
    private val http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    /** Static fallbacks when APIs are unreachable (approx bazaar/AH). */
    private val fallback = mapOf(
        "RECOMBOBULATOR_3000" to 9_800_000.0,
        "HOT_POTATO_BOOK" to 80_000.0,
        "FUMING_POTATO_BOOK" to 1_200_000.0,
        "JUDGEMENT_CORE" to 185_000_000.0,
        "OVERFLUX_CAPACITOR" to 42_000_000.0,
        "DYE_BYZANTIUM" to 95_000_000.0,
        "SCYTHE_BLADE" to 8_500_000.0,
        "MINOS_RELIC" to 55_000_000.0,
        "RADIOACTIVE_VIAL" to 120_000_000.0,
        "NECRON_HANDLE" to 150_000_000.0,
        "DIVAN_ALLOY" to 180_000_000.0,
        "IMPLOSION_SCROLL" to 200_000_000.0,
        "WITHER_SHIELD_SCROLL" to 180_000_000.0,
        "SHADOW_WARP_SCROLL" to 160_000_000.0,
        "CROPIE" to 120_000.0,
        "SQUASH" to 400_000.0,
        "FERMENTO" to 1_500_000.0,
    )

    @Volatile
    var lastUpdatedMs: Long = 0L
        private set

    @Volatile
    var status: PriceStatus = PriceStatus.Idle
        private set

    /** Bumped whenever prices change, so sorted GUI lists re-sort once instead of every frame. */
    @Volatile
    var revision: Long = 0L
        private set

    /** Items Coflnet has no price for (404 / empty); not re-asked until the game restarts. */
    private val coflnetMisses = ConcurrentHashMap.newKeySet<String>()

    private class HttpStatusException(val code: Int, url: String) : Exception("HTTP $code from $url")

    fun load() {
        when (val read = SafeFiles.read(cachePath)) {
            SafeFiles.ReadResult.Missing -> Unit
            is SafeFiles.ReadResult.Failed -> AllDropsClient.LOGGER.warn("Failed to read price cache", read.error)
            is SafeFiles.ReadResult.Ok -> try {
                val obj = gson.fromJson(read.text, JsonObject::class.java)
                if (obj != null) {
                    lastUpdatedMs = obj.get("updated")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L
                    obj.getAsJsonObject("prices")?.entrySet()?.forEach { (k, v) ->
                        // Skip single bad values instead of failing the whole cache.
                        val price = runCatching { v.asDouble }.getOrNull()
                        if (price != null && price.isFinite() && price > 0) prices[k] = price
                    }
                }
            } catch (e: Exception) {
                SafeFiles.backupCorrupt(cachePath)
                AllDropsClient.LOGGER.warn("Price cache is corrupt; ignoring it", e)
            }
        }
        // Seed fallbacks for anything missing
        fallback.forEach { (id, v) -> prices.putIfAbsent(id, v) }
        revision++
        refreshAsync(force = prices.size < 20)
    }

    fun refreshAsync(force: Boolean = false) {
        if (!force && System.currentTimeMillis() - lastUpdatedMs < 15 * 60_000L) return
        if (!refreshing.compareAndSet(false, true)) return
        status = PriceStatus.Refreshing
        executor.execute {
            val ok = mutableListOf<String>()
            val failures = mutableListOf<String>()
            try {
                runSource("Bazaar", ok, failures) { fetchBazaar() }
                runSource("Coflnet", ok, failures) { fetchCoflnetForMissing() }
                val now = System.currentTimeMillis()
                if (ok.isNotEmpty()) {
                    lastUpdatedMs = now
                    saveCache()
                    status = PriceStatus.Updated(now, ok.toList())
                    AllDropsClient.LOGGER.info("Price store refreshed from {} ({} ids)", ok, prices.size)
                } else {
                    status = PriceStatus.Failed(now, failures.joinToString("; ").ifEmpty { "no source answered" })
                    AllDropsClient.LOGGER.warn("Price refresh failed: {}", failures)
                }
            } catch (e: Exception) {
                status = PriceStatus.Failed(System.currentTimeMillis(), e.message ?: e.javaClass.simpleName)
                AllDropsClient.LOGGER.warn("Price refresh crashed", e)
            } finally {
                revision++
                refreshing.set(false)
            }
        }
    }

    private inline fun runSource(name: String, ok: MutableList<String>, failures: MutableList<String>, block: () -> Int) {
        try {
            val n = block()
            if (n > 0) ok += name else failures += "$name returned no prices"
        } catch (e: Exception) {
            failures += "$name: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    /** GET returning a parsed JSON object; throws on non-2xx or a body that is not a JSON object. */
    private fun getJson(url: String, timeoutSec: Long): JsonObject {
        val req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(Duration.ofSeconds(timeoutSec))
            .header("User-Agent", "AllDrops/0.1 (Fabric rare-drop tracker)")
            .header("Accept", "application/json")
            .GET()
            .build()
        val res = http.send(req, HttpResponse.BodyHandlers.ofString())
        if (res.statusCode() !in 200..299) throw HttpStatusException(res.statusCode(), url)
        return gson.fromJson(res.body(), JsonObject::class.java)
            ?: throw IllegalStateException("empty body from $url")
    }

    fun get(id: String): Double {
        val clean = id.substringBefore(';')
        return prices[id] ?: prices[clean] ?: fallback[id] ?: fallback[clean] ?: 0.0
    }

    fun totalObtainedValue(): Double {
        var sum = 0.0
        for (entry in DropCatalog.all()) {
            val got = ProgressStore.get(entry.safeId) ?: continue
            sum += get(entry.safeId) * got.count
        }
        // Also count history-only values when progress empty for that id
        if (sum <= 0.0) {
            for (h in DropHistoryStore.all()) {
                sum += get(h.id).takeIf { it > 0 } ?: h.estimatedValue
            }
        }
        return sum
    }

    /** History total using live prices when known. */
    fun totalHistoryValue(): Double =
        DropHistoryStore.all().sumOf { h ->
            val live = get(h.id)
            if (live > 0) live else h.estimatedValue
        }

    fun format(v: Double): String = when {
        v >= 1_000_000_000 -> "${"%.2f".format(v / 1_000_000_000)}b"
        v >= 1_000_000 -> "${"%.2f".format(v / 1_000_000)}m"
        v >= 1_000 -> "${"%.1f".format(v / 1_000)}k"
        else -> "%.0f".format(v)
    }

    /** @return number of prices updated */
    private fun fetchBazaar(): Int {
        val root = getJson("https://api.hypixel.net/v2/skyblock/bazaar", 12)
        if (root.get("success")?.asBoolean != true) {
            throw IllegalStateException(root.get("cause")?.asString ?: "Bazaar answered success=false")
        }
        val products = root.getAsJsonObject("products") ?: return 0
        var n = 0
        for ((id, el) in products.entrySet()) {
            val qs = el.takeIf { it.isJsonObject }?.asJsonObject?.getAsJsonObject("quick_status") ?: continue
            // Prefer buy price (what you'd pay); fall back to sell
            val buy = runCatching { qs.get("buyPrice")?.asDouble }.getOrNull() ?: 0.0
            val sell = runCatching { qs.get("sellPrice")?.asDouble }.getOrNull() ?: 0.0
            val price = when {
                buy > 0 && buy.isFinite() -> buy
                sell > 0 && sell.isFinite() -> sell
                else -> 0.0
            }
            if (price > 0) {
                prices[id] = price
                n++
            }
        }
        return n
    }

    /** @return number of prices found; throws only if every request failed with an error. */
    private fun fetchCoflnetForMissing(): Int {
        val needed = DropCatalog.all().map { it.safeId }
            .filter { get(it) <= 0.0 && it !in coflnetMisses }
            .take(40)
        if (needed.isEmpty()) return 1 // nothing to do counts as success
        var found = 0
        var errors = 0
        var lastError: Exception? = null
        for (id in needed) {
            val tag = id.substringBefore(';')
            try {
                val obj = getJson("https://sky.coflnet.com/api/item/price/$tag", 6)
                val median = runCatching { obj.get("median")?.asDouble ?: obj.get("mean")?.asDouble }.getOrNull() ?: 0.0
                if (median > 0 && median.isFinite()) {
                    prices[id] = median
                    prices[tag] = median
                    found++
                } else {
                    coflnetMisses.add(id)
                }
            } catch (e: HttpStatusException) {
                if (e.code == 404 || e.code == 204) {
                    coflnetMisses.add(id)
                } else {
                    errors++
                    lastError = e
                }
                if (e.code == 429) break // rate limited — stop this pass
            } catch (e: Exception) {
                errors++
                lastError = e
            }
            Thread.sleep(80)
        }
        if (found == 0 && errors > 0) throw lastError ?: IllegalStateException("all requests failed")
        return found.coerceAtLeast(if (errors == 0) 1 else 0)
    }

    private fun saveCache() {
        try {
            val obj = JsonObject()
            obj.addProperty("updated", lastUpdatedMs)
            val map = JsonObject()
            prices.forEach { (k, v) -> map.addProperty(k, v) }
            obj.add("prices", map)
            SafeFiles.writeAtomic(cachePath, gson.toJson(obj))
        } catch (e: Exception) {
            AllDropsClient.LOGGER.warn("Failed to save price cache", e)
        }
    }

    /** Short status line for the GUI, e.g. "Prices updated 4m ago". */
    fun statusLine(now: Long = System.currentTimeMillis()): String = when (val s = status) {
        PriceStatus.Idle -> if (lastUpdatedMs > 0) "Prices from cache (${ago(now - lastUpdatedMs)})" else "Prices: offline estimates"
        PriceStatus.Refreshing -> "Refreshing prices…"
        is PriceStatus.Updated -> "Prices updated ${ago(now - s.at)}"
        is PriceStatus.Failed -> "Price refresh failed: ${s.reason}"
    }

    private fun ago(ms: Long): String {
        val m = (ms / 60_000L).coerceAtLeast(0)
        return when {
            m < 1 -> "just now"
            m < 60 -> "${m}m ago"
            m < 48 * 60 -> "${m / 60}h ago"
            else -> "${m / 1440}d ago"
        }
    }
}
