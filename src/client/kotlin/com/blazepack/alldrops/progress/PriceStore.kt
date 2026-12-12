package com.blazepack.alldrops.progress

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.core.PriceIds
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

enum class PriceSource(val label: String) {
    BAZAAR("Bazaar"),
    AUCTION_SALES("Auction House · median of recent sales"),
    LOWEST_BIN("Auction House · lowest BIN"),
}

/**
 * One item's market data. [value] is the single number the GUI sorts and totals by:
 * - Bazaar: the insta-sell price (top buy order) — what the item is worth if you sell it now.
 * - Auction House: the median of recent sales (robust to bait and overpriced listings); the
 *   lowest BIN is only used until sales data has been fetched, and is labelled as such.
 */
data class PriceQuote(
    val value: Double,
    val source: PriceSource,
    val updatedAt: Long,
    val instaBuy: Double? = null,
    val instaSell: Double? = null,
    val lowestBin: Double? = null,
    val salesMin: Double? = null,
    val salesMax: Double? = null,
    val salesVolume: Double? = null,
)

/**
 * Live SkyBlock prices from real market data only:
 * - Hypixel Bazaar API (`/v2/skyblock/bazaar`), refreshed every 5 minutes.
 * - Coflnet lowest BIN for every auction item (`/api/prices/neu`, one request), every 15 minutes.
 * - Coflnet recent-sales median per auction item (`/api/item/price/<tag>`), each refreshed hourly,
 *   fetched gradually in the background (rate-friendly).
 *
 * There are no hardcoded prices any more: an item without market data shows as unknown.
 * Quotes are cached on disk with their timestamps, so the GUI can say how old they are.
 */
object PriceStore {
    private val gson = Gson()
    private val quotes = ConcurrentHashMap<String, PriceQuote>()
    private val cachePath = FabricLoader.getInstance().configDir.resolve("alldrops/prices.json")
    private val refreshing = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "alldrops-prices").apply { isDaemon = true }
    }
    private val http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    private const val BAZAAR_TTL = 5 * 60_000L
    private const val LBIN_TTL = 15 * 60_000L
    private const val SALES_TTL = 60 * 60_000L
    private const val SALES_PER_PASS = 40

    @Volatile
    var bazaarUpdatedMs: Long = 0L
        private set
    @Volatile
    var auctionUpdatedMs: Long = 0L
        private set
    /** Kept for callers that show one "last updated" time: the newest of the sources. */
    val lastUpdatedMs: Long get() = maxOf(bazaarUpdatedMs, auctionUpdatedMs)

    @Volatile
    var status: PriceStatus = PriceStatus.Idle
        private set

    /** Bumped whenever prices change, so sorted GUI lists re-sort once instead of every frame. */
    @Volatile
    var revision: Long = 0L
        private set

    private val salesFetchedAt = ConcurrentHashMap<String, Long>()
    private val salesMisses = ConcurrentHashMap.newKeySet<String>()

    private class HttpStatusException(val code: Int, url: String) : Exception("HTTP $code from $url")

    fun load() {
        when (val read = SafeFiles.read(cachePath)) {
            SafeFiles.ReadResult.Missing -> Unit
            is SafeFiles.ReadResult.Failed -> AllDropsClient.LOGGER.warn("Failed to read price cache", read.error)
            is SafeFiles.ReadResult.Ok -> try {
                val obj = gson.fromJson(read.text, JsonObject::class.java)
                // Version 1 caches mixed in hardcoded fallback prices; they are discarded.
                if (obj != null && obj.get("version")?.asInt == 2) {
                    bazaarUpdatedMs = obj.get("bazaarAt")?.asLong ?: 0L
                    auctionUpdatedMs = obj.get("auctionAt")?.asLong ?: 0L
                    obj.getAsJsonObject("quotes")?.entrySet()?.forEach { (k, v) ->
                        val q = runCatching { gson.fromJson(v, PriceQuote::class.java) }.getOrNull()
                        if (q != null && q.value.isFinite() && q.value > 0) {
                            quotes[k] = q
                            if (q.source == PriceSource.AUCTION_SALES) salesFetchedAt[k] = q.updatedAt
                        }
                    }
                }
            } catch (e: Exception) {
                SafeFiles.backupCorrupt(cachePath)
                AllDropsClient.LOGGER.warn("Price cache is corrupt; ignoring it", e)
            }
        }
        revision++
        refreshAsync()
    }

    /** Cheap to call every frame: only starts work when a source is stale and nothing is running. */
    fun refreshAsync(force: Boolean = false) {
        val now = System.currentTimeMillis()
        val bazaarDue = force || now - bazaarUpdatedMs > BAZAAR_TTL
        val auctionDue = force || now - auctionUpdatedMs > LBIN_TTL
        val salesDue = staleSalesIds(now).isNotEmpty()
        if (!bazaarDue && !auctionDue && !salesDue) return
        if (!refreshing.compareAndSet(false, true)) return
        status = PriceStatus.Refreshing
        executor.execute {
            val ok = mutableListOf<String>()
            val failures = mutableListOf<String>()
            try {
                if (bazaarDue) runSource("Bazaar", ok, failures) { fetchBazaar() }
                if (auctionDue) runSource("Lowest BIN", ok, failures) { fetchLowestBins() }
                revision++
                runSource("Auction sales", ok, failures) { fetchSalesMedians() }
                val now2 = System.currentTimeMillis()
                saveCache()
                status = if (ok.isNotEmpty() || failures.isEmpty()) {
                    PriceStatus.Updated(now2, ok.toList())
                } else {
                    PriceStatus.Failed(now2, failures.joinToString("; "))
                }
                if (failures.isNotEmpty()) AllDropsClient.LOGGER.warn("Price refresh problems: {}", failures)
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
            if (n > 0) ok += name
        } catch (e: Exception) {
            failures += "$name: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun getJson(url: String, timeoutSec: Long): JsonObject {
        val req = HttpRequest.newBuilder()
            .uri(URI.create(url))
            .timeout(Duration.ofSeconds(timeoutSec))
            .header("User-Agent", "AllDrops/0.2 (Fabric rare-drop tracker)")
            .header("Accept", "application/json")
            .GET()
            .build()
        val res = http.send(req, HttpResponse.BodyHandlers.ofString())
        if (res.statusCode() !in 200..299) throw HttpStatusException(res.statusCode(), url.substringBefore('?'))
        return gson.fromJson(res.body(), JsonObject::class.java)
            ?: throw IllegalStateException("empty body from $url")
    }

    private fun isBook(id: String) = DropCatalog.meta(id)?.material == "minecraft:enchanted_book"
    private fun isPet(id: String) = DropCatalog.get(id)?.safeDetect == "pet_drop" ||
        DropCatalog.meta(id)?.lore?.lastOrNull()?.endsWith("PET") == true

    private fun Double?.positive(): Double? = this?.takeIf { it.isFinite() && it > 0 }

    /** @return number of catalog items priced from the Bazaar */
    private fun fetchBazaar(): Int {
        val root = getJson("https://api.hypixel.net/v2/skyblock/bazaar", 15)
        if (root.get("success")?.asBoolean != true) {
            throw IllegalStateException(root.get("cause")?.asString ?: "Bazaar answered success=false")
        }
        val products = root.getAsJsonObject("products") ?: return 0
        val now = System.currentTimeMillis()
        var n = 0
        for (entry in DropCatalog.all()) {
            val id = entry.safeId
            val product = PriceIds.bazaarCandidates(id, isBook(id))
                .firstNotNullOfOrNull { products.getAsJsonObject(it) } ?: continue
            val qs = product.getAsJsonObject("quick_status") ?: continue
            // quick_status.sellPrice = top buy order (insta-sell), buyPrice = lowest sell offer (insta-buy).
            val instaSell = runCatching { qs.get("sellPrice")?.asDouble }.getOrNull().positive()
            val instaBuy = runCatching { qs.get("buyPrice")?.asDouble }.getOrNull().positive()
            val value = instaSell ?: instaBuy ?: continue
            quotes[id] = PriceQuote(value, PriceSource.BAZAAR, now, instaBuy = instaBuy, instaSell = instaSell)
            n++
        }
        bazaarUpdatedMs = now
        return n.coerceAtLeast(1)
    }

    /** Lowest BIN for every auction item in one request; only fills items without fresher sales data. */
    private fun fetchLowestBins(): Int {
        val root = getJson("https://sky.coflnet.com/api/prices/neu", 30)
        val now = System.currentTimeMillis()
        var n = 0
        for (entry in DropCatalog.all()) {
            val id = entry.safeId
            if (quotes[id]?.source == PriceSource.BAZAAR) continue
            val lbin = runCatching { root.get(id)?.asDouble }.getOrNull().positive() ?: continue
            val existing = quotes[id]
            quotes[id] = if (existing?.source == PriceSource.AUCTION_SALES) {
                existing.copy(lowestBin = lbin)
            } else {
                PriceQuote(lbin, PriceSource.LOWEST_BIN, now, lowestBin = lbin)
            }
            n++
        }
        auctionUpdatedMs = now
        return n.coerceAtLeast(1)
    }

    private fun staleSalesIds(now: Long): List<String> = DropCatalog.all().asSequence()
        .map { it.safeId }
        .filter { quotes[it]?.source != PriceSource.BAZAAR && it !in salesMisses }
        .filter { now - (salesFetchedAt[it] ?: 0L) > SALES_TTL }
        .toList()

    /** Median of recent auction sales, a batch at a time, oldest data first. */
    private fun fetchSalesMedians(): Int {
        val now = System.currentTimeMillis()
        val batch = staleSalesIds(now).sortedBy { salesFetchedAt[it] ?: 0L }.take(SALES_PER_PASS)
        var found = 0
        var errors = 0
        for (id in batch) {
            val query = PriceIds.coflnetSalesQuery(id, isPet(id))
            if (query == null) {
                salesMisses.add(id)
                continue
            }
            try {
                val obj = getJson("https://sky.coflnet.com/api/item/price/$query", 10)
                val median = runCatching { obj.get("median")?.asDouble }.getOrNull().positive()
                val volume = runCatching { obj.get("volume")?.asDouble }.getOrNull()
                salesFetchedAt[id] = System.currentTimeMillis()
                if (median == null || (volume ?: 0.0) <= 0.0) continue
                val prev = quotes[id]
                quotes[id] = PriceQuote(
                    value = median,
                    source = PriceSource.AUCTION_SALES,
                    updatedAt = System.currentTimeMillis(),
                    lowestBin = prev?.lowestBin,
                    salesMin = runCatching { obj.get("min")?.asDouble }.getOrNull().positive(),
                    salesMax = runCatching { obj.get("max")?.asDouble }.getOrNull().positive(),
                    salesVolume = volume,
                )
                found++
                if (found % 10 == 0) revision++
            } catch (e: HttpStatusException) {
                if (e.code == 404 || e.code == 400) salesMisses.add(id) else errors++
                if (e.code == 429) break // rate limited — continue next pass
            } catch (e: Exception) {
                errors++
            }
            Thread.sleep(350)
        }
        if (found == 0 && errors > 0 && errors == batch.size) throw IllegalStateException("$errors requests failed")
        return found
    }

    fun quote(id: String): PriceQuote? = quotes[id]

    fun get(id: String): Double = quotes[id]?.value ?: 0.0

    fun totalObtainedValue(): Double {
        var sum = 0.0
        for (entry in DropCatalog.all()) {
            val got = ProgressStore.get(entry.safeId) ?: continue
            sum += get(entry.safeId) * got.count
        }
        return sum
    }

    /** History total using live prices when known, otherwise the value recorded at drop time. */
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

    private fun saveCache() {
        try {
            val obj = JsonObject()
            obj.addProperty("version", 2)
            obj.addProperty("bazaarAt", bazaarUpdatedMs)
            obj.addProperty("auctionAt", auctionUpdatedMs)
            val map = JsonObject()
            quotes.forEach { (k, v) -> map.add(k, gson.toJsonTree(v)) }
            obj.add("quotes", map)
            SafeFiles.writeAtomic(cachePath, gson.toJson(obj))
        } catch (e: Exception) {
            AllDropsClient.LOGGER.warn("Failed to save price cache", e)
        }
    }

    /** Short status line for the GUI, e.g. "Bazaar 2m ago · AH 9m ago". */
    fun statusLine(now: Long = System.currentTimeMillis()): String {
        val s = status
        if (s is PriceStatus.Failed && quotes.isEmpty()) return "Price refresh failed: ${s.reason}"
        if (bazaarUpdatedMs == 0L && auctionUpdatedMs == 0L) {
            return if (s == PriceStatus.Refreshing) "Fetching live prices…" else "No price data yet"
        }
        val parts = buildList {
            if (bazaarUpdatedMs > 0) add("Bazaar ${ago(now - bazaarUpdatedMs)}")
            if (auctionUpdatedMs > 0) add("AH ${ago(now - auctionUpdatedMs)}")
        }
        val suffix = when (s) {
            PriceStatus.Refreshing -> " · refreshing…"
            is PriceStatus.Failed -> " · last refresh failed"
            else -> ""
        }
        return "Prices: " + parts.joinToString(" · ") + suffix
    }

    fun ago(ms: Long): String {
        val m = (ms / 60_000L).coerceAtLeast(0)
        return when {
            m < 1 -> "just now"
            m < 60 -> "${m}m ago"
            m < 48 * 60 -> "${m / 60}h ago"
            else -> "${m / 1440}d ago"
        }
    }
}
