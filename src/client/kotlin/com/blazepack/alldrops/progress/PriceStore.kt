package com.blazepack.alldrops.progress

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.catalog.DropCatalog
import com.google.gson.Gson
import com.google.gson.JsonObject
import net.fabricmc.loader.api.FabricLoader
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Live SkyBlock prices (Hypixel Bazaar + Coflnet AH fallback), cached locally.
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

    fun load() {
        try {
            if (Files.isRegularFile(cachePath)) {
                Files.newBufferedReader(cachePath).use { reader ->
                    val obj = gson.fromJson(reader, JsonObject::class.java) ?: return
                    lastUpdatedMs = obj.get("updated")?.asLong ?: 0L
                    val map = obj.getAsJsonObject("prices") ?: return
                    for ((k, v) in map.entrySet()) {
                        prices[k] = v.asDouble
                    }
                }
            }
        } catch (e: Exception) {
            AllDropsClient.LOGGER.warn("Failed to load price cache", e)
        }
        // Seed fallbacks for anything missing
        fallback.forEach { (id, v) -> prices.putIfAbsent(id, v) }
        refreshAsync(force = prices.size < 20)
    }

    fun refreshAsync(force: Boolean = false) {
        if (!force && System.currentTimeMillis() - lastUpdatedMs < 15 * 60_000L) return
        if (!refreshing.compareAndSet(false, true)) return
        executor.execute {
            try {
                fetchBazaar()
                fetchCoflnetForMissing()
                lastUpdatedMs = System.currentTimeMillis()
                saveCache()
                AllDropsClient.LOGGER.info("Price store refreshed ({} ids)", prices.size)
            } catch (e: Exception) {
                AllDropsClient.LOGGER.warn("Price refresh failed: {}", e.message)
            } finally {
                refreshing.set(false)
            }
        }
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

    private fun fetchBazaar() {
        val req = HttpRequest.newBuilder()
            .uri(URI.create("https://api.hypixel.net/v2/skyblock/bazaar"))
            .timeout(Duration.ofSeconds(12))
            .header("User-Agent", "AllDrops/0.1 (Fabric rare-drop tracker)")
            .GET()
            .build()
        val body = http.send(req, HttpResponse.BodyHandlers.ofString()).body()
        val root = gson.fromJson(body, JsonObject::class.java) ?: return
        if (root.get("success")?.asBoolean != true) return
        val products = root.getAsJsonObject("products") ?: return
        for ((id, el) in products.entrySet()) {
            val prod = el.asJsonObject
            val qs = prod.getAsJsonObject("quick_status") ?: continue
            // Prefer buy price (what you'd pay); fall back to sell
            val buy = qs.get("buyPrice")?.asDouble ?: 0.0
            val sell = qs.get("sellPrice")?.asDouble ?: 0.0
            val price = when {
                buy > 0 -> buy
                sell > 0 -> sell
                else -> 0.0
            }
            if (price > 0) prices[id] = price
        }
    }

    private fun fetchCoflnetForMissing() {
        val needed = DropCatalog.all().map { it.safeId }.filter { get(it) <= 0.0 }.take(40)
        for (id in needed) {
            try {
                val tag = id.substringBefore(';')
                val req = HttpRequest.newBuilder()
                    .uri(URI.create("https://sky.coflnet.com/api/item/price/$tag"))
                    .timeout(Duration.ofSeconds(6))
                    .header("User-Agent", "AllDrops/0.1")
                    .GET()
                    .build()
                val body = http.send(req, HttpResponse.BodyHandlers.ofString()).body()
                val obj = gson.fromJson(body, JsonObject::class.java) ?: continue
                val median = obj.get("median")?.asDouble ?: obj.get("mean")?.asDouble ?: 0.0
                if (median > 0) {
                    prices[id] = median
                    prices[tag] = median
                }
                Thread.sleep(80)
            } catch (_: Exception) {
                // ignore single failures
            }
        }
    }

    private fun saveCache() {
        try {
            Files.createDirectories(cachePath.parent)
            val obj = JsonObject()
            obj.addProperty("updated", lastUpdatedMs)
            val map = JsonObject()
            prices.forEach { (k, v) -> map.addProperty(k, v) }
            obj.add("prices", map)
            Files.newBufferedWriter(cachePath).use { gson.toJson(obj, it) }
        } catch (e: Exception) {
            AllDropsClient.LOGGER.warn("Failed to save price cache", e)
        }
    }
}
