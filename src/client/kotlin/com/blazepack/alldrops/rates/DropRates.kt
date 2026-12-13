package com.blazepack.alldrops.rates

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.catalog.DropEntry
import com.blazepack.alldrops.core.AppliedModifier
import com.blazepack.alldrops.core.DropModifiers
import com.blazepack.alldrops.core.ModifierFile
import com.blazepack.alldrops.core.ModifierItem
import com.blazepack.alldrops.core.ModifierStatus
import com.blazepack.alldrops.progress.ElectionStore
import com.google.gson.Gson
import com.google.gson.JsonObject
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/** One RNG meter an item can be selected in, with the score needed to guarantee it. */
data class RngMeterSlot(val meter: String, val score: Long)

/**
 * Drop-rate modifiers (data/drops/modifiers.json) and RNG meter requirements (rng_meter.json),
 * evaluated against the live mayor / calendar state. Results are cached per item for a few
 * seconds so cards can show a badge without re-evaluating every frame.
 */
object DropRates {
    private val gson = Gson()
    private var bundled = ModifierFile()
    private var remote: ModifierFile? = null
    private var file = ModifierFile()
    private val rng = HashMap<String, List<RngMeterSlot>>()
    private val cache = HashMap<String, Pair<Long, List<AppliedModifier>>>()
    private const val CACHE_MS = 5_000L

    fun load() {
        bundled = try {
            read("modifiers.json")?.let { gson.fromJson(it, ModifierFile::class.java) } ?: ModifierFile()
        } catch (ex: Exception) {
            AllDropsClient.LOGGER.error("Bundled modifiers.json is unreadable", ex)
            ModifierFile()
        }
        file = DropModifiers.merge(bundled, remote)
        rng.clear()
        read("rng_meter.json")?.let { text ->
            val meters = gson.fromJson(text, JsonObject::class.java)?.getAsJsonObject("meters") ?: return@let
            for ((id, arr) in meters.entrySet()) {
                rng[id] = arr.asJsonArray.mapNotNull { el ->
                    val o = el.asJsonObject
                    val m = o.get("meter")?.asString ?: return@mapNotNull null
                    RngMeterSlot(m, o.get("score")?.asLong ?: 0L)
                }
            }
        }
        cache.clear()
        AllDropsClient.LOGGER.info("Loaded {} drop-rate modifiers, {} RNG meter items", file.modifiers.orEmpty().size, rng.size)
    }

    /** Called on the client thread with a downloaded modifiers file (see [RemoteData]). */
    fun applyRemote(downloaded: ModifierFile) {
        remote = downloaded
        file = DropModifiers.merge(bundled, downloaded)
        cache.clear()
    }

    /** SkyBlock years whose Vincent picks are known, for the settings page. */
    fun vincentYears(): List<Int> = file.vincent.orEmpty().keys.mapNotNull { it.toIntOrNull() }.sorted()

    fun rngMeters(id: String): List<RngMeterSlot> = rng[id].orEmpty()

    fun vincentSource(): String? = file.vincentSource

    fun applied(e: DropEntry): List<AppliedModifier> {
        val now = System.currentTimeMillis()
        val key = e.safeId + "#" + ElectionStore.revision
        cache[key]?.let { (at, list) -> if (now - at < CACHE_MS) return list }
        val item = ModifierItem(e.safeId, e.safeCategory, e.safeSubgroup, e.safeSources, e.safeDetect, rng.containsKey(e.safeId))
        val list = try {
            DropModifiers.forItem(file, item, ElectionStore.live(now))
        } catch (ex: Exception) {
            AllDropsClient.LOGGER.warn("Modifier evaluation failed for {}", e.safeId, ex)
            emptyList()
        }
        if (cache.size > 2000) cache.clear()
        cache[key] = now to list
        return list
    }

    /** A card badge: "×3" (documented multiplier), "▲" (boost without one), "LIVE" (event-only item, window open). */
    enum class BadgeKind { MULTIPLIER, BOOST, LIVE }
    data class Badge(val text: String, val kind: BadgeKind)

    fun badge(e: DropEntry): Badge? {
        val active = applied(e).filter { it.status == ModifierStatus.ACTIVE }
        val best = active.mapNotNull { it.multiplier }.maxOrNull()
        return when {
            best != null && best > 1.0 -> Badge("×" + if (best % 1.0 == 0.0) best.toInt().toString() else "%.1f".format(best), BadgeKind.MULTIPLIER)
            active.any { !it.gates && it.partialSources == null && it.def.kind != "permanent" } -> Badge("▲", BadgeKind.BOOST)
            active.any { it.gates } -> Badge("LIVE", BadgeKind.LIVE)
            else -> null
        }
    }

    private fun read(name: String): String? {
        val stream: InputStream = DropRates::class.java.classLoader.getResourceAsStream("data/alldrops/drops/$name")
            ?: java.io.File("data/drops/$name").takeIf { it.isFile }?.inputStream()
            ?: run {
                AllDropsClient.LOGGER.warn("{} not found; drop-rate info disabled", name)
                return null
            }
        return try {
            stream.use { InputStreamReader(it, StandardCharsets.UTF_8).readText() }
        } catch (ex: Exception) {
            AllDropsClient.LOGGER.error("Failed to read {}", name, ex)
            null
        }
    }
}
