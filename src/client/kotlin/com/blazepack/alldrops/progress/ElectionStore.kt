package com.blazepack.alldrops.progress

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.core.LiveState
import com.google.gson.Gson
import com.google.gson.JsonObject
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Current mayor, minister and their perks from Hypixel's public election endpoint
 * (no API key needed). Refreshed every 20 minutes while the mod is used; until the first answer
 * arrives (or if it fails) [live] reports no perks, so perk-based modifiers show "unknown"
 * instead of a stale guess.
 */
object ElectionStore {
    private const val URL = "https://api.hypixel.net/v2/resources/skyblock/election"
    private const val TTL = 20 * 60_000L
    private const val RETRY = 2 * 60_000L

    private val gson = Gson()
    private val busy = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "alldrops-election").apply { isDaemon = true } }
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build()

    data class Snapshot(val mayor: String, val minister: String?, val perks: Set<String>, val fetchedAt: Long)

    @Volatile
    var snapshot: Snapshot? = null
        private set

    @Volatile
    var lastError: String? = null
        private set

    /** Bumped whenever the snapshot changes, for GUI caches. */
    @Volatile
    var revision: Long = 0L
        private set

    @Volatile
    private var lastAttempt = 0L

    fun live(now: Long = System.currentTimeMillis()): LiveState {
        val s = snapshot ?: return LiveState(now)
        return LiveState(now, s.perks, s.mayor, s.minister)
    }

    /** Cheap to call every frame: starts a background fetch only when the data is stale. */
    fun refreshAsync() {
        val now = System.currentTimeMillis()
        val age = now - (snapshot?.fetchedAt ?: 0L)
        if (age < TTL || now - lastAttempt < RETRY) return
        if (!busy.compareAndSet(false, true)) return
        lastAttempt = now
        executor.execute {
            try {
                snapshot = fetch()
                lastError = null
                revision++
            } catch (e: Exception) {
                lastError = e.message ?: e.javaClass.simpleName
                AllDropsClient.LOGGER.warn("Election data unavailable: {}", lastError)
            } finally {
                busy.set(false)
            }
        }
    }

    private fun fetch(): Snapshot {
        val req = HttpRequest.newBuilder(URI.create(URL))
            .timeout(Duration.ofSeconds(10))
            .header("User-Agent", "AllDrops/0.2 (Fabric rare-drop tracker)")
            .GET().build()
        val res = http.send(req, HttpResponse.BodyHandlers.ofString())
        if (res.statusCode() !in 200..299) throw IllegalStateException("HTTP ${res.statusCode()}")
        val root = gson.fromJson(res.body(), JsonObject::class.java) ?: throw IllegalStateException("empty body")
        val mayor = root.getAsJsonObject("mayor") ?: throw IllegalStateException("no mayor")
        val perks = linkedSetOf<String>()
        mayor.getAsJsonArray("perks")?.forEach { p -> p.asJsonObject.get("name")?.asString?.let(perks::add) }
        val minister = mayor.getAsJsonObject("minister")
        minister?.getAsJsonObject("perk")?.get("name")?.asString?.let(perks::add)
        return Snapshot(
            mayor = mayor.get("name")?.asString ?: "?",
            minister = minister?.get("name")?.asString,
            perks = perks,
            fetchedAt = System.currentTimeMillis(),
        )
    }

    fun statusLine(): String {
        val s = snapshot ?: return lastError?.let { "Mayor data unavailable ($it)" } ?: "Loading mayor data…"
        return "Mayor ${s.mayor}" + (s.minister?.let { " · Minister $it" } ?: "")
    }
}
