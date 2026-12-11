package com.blazepack.alldrops.progress

import com.blazepack.alldrops.AllDropsClient
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import net.fabricmc.loader.api.FabricLoader
import java.nio.file.Files

data class ObtainedEntry(val at: Long = 0L, var count: Int = 1)

/** Gson nulls Kotlin defaults — keep maps nullable and normalize. */
data class ProfileProgress(val obtained: MutableMap<String, ObtainedEntry>? = null)

data class ProgressFile(val profiles: MutableMap<String, ProfileProgress>? = null)

/**
 * Profile-scoped collection progress.
 * Profile id resolution (Hypixel) comes later — until then uses "default".
 */
object ProgressStore {
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val path = FabricLoader.getInstance().configDir.resolve("alldrops/progress.json")
    private var profiles: MutableMap<String, MutableMap<String, ObtainedEntry>> = linkedMapOf()
    private var activeProfile = "default"

    init {
        load()
    }

    fun load() {
        try {
            if (Files.isRegularFile(path)) {
                Files.newBufferedReader(path).use { reader ->
                    val parsed = gson.fromJson(reader, ProgressFile::class.java)
                    profiles = linkedMapOf()
                    parsed?.profiles?.forEach { (profileId, progress) ->
                        val map = linkedMapOf<String, ObtainedEntry>()
                        progress.obtained?.forEach { (itemId, entry) ->
                            map[itemId] = entry
                        }
                        profiles[profileId] = map
                    }
                }
            }
        } catch (e: Exception) {
            AllDropsClient.LOGGER.error("Failed to load progress", e)
            profiles = linkedMapOf()
        }
    }

    fun save() {
        try {
            Files.createDirectories(path.parent)
            val out = ProgressFile(
                profiles = profiles.mapValues { (_, obtained) ->
                    ProfileProgress(obtained = obtained)
                }.toMutableMap(),
            )
            Files.newBufferedWriter(path).use { writer ->
                gson.toJson(out, writer)
            }
        } catch (e: Exception) {
            AllDropsClient.LOGGER.error("Failed to save progress", e)
        }
    }

    fun setProfile(id: String) {
        activeProfile = id.ifBlank { "default" }
    }

    private fun obtainedMap(): MutableMap<String, ObtainedEntry> =
        profiles.getOrPut(activeProfile) { linkedMapOf() }

    /** @return true if this is the first time obtaining the item */
    fun markObtained(id: String): Boolean {
        if (id.isBlank()) return false
        val map = obtainedMap()
        val existing = map[id]
        return if (existing == null) {
            map[id] = ObtainedEntry(at = System.currentTimeMillis(), count = 1)
            save()
            true
        } else {
            existing.count += 1
            save()
            false
        }
    }

    fun isObtained(id: String): Boolean = obtainedMap().containsKey(id)

    fun obtainedCount(): Int = obtainedMap().size

    fun get(id: String): ObtainedEntry? = obtainedMap()[id]

    /** Wipe all obtained marks for every profile. */
    fun clearAll() {
        profiles.clear()
        save()
    }
}
