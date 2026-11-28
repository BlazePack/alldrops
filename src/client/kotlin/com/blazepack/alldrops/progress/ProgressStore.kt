package com.blazepack.alldrops.progress

import com.blazepack.alldrops.AllDropsClient
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import net.fabricmc.loader.api.FabricLoader
import java.nio.file.Files

data class ObtainedEntry(val at: Long, var count: Int = 1)

data class ProfileProgress(val obtained: MutableMap<String, ObtainedEntry> = linkedMapOf())

data class ProgressFile(val profiles: MutableMap<String, ProfileProgress> = linkedMapOf())

/**
 * Profile-scoped collection progress.
 * Profile id resolution (Hypixel) comes later — until then uses "default".
 */
object ProgressStore {
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val path = FabricLoader.getInstance().configDir.resolve("alldrops/progress.json")
    private var data = ProgressFile()
    private var activeProfile = "default"

    init {
        load()
    }

    fun load() {
        try {
            if (Files.isRegularFile(path)) {
                Files.newBufferedReader(path).use { reader ->
                    data = gson.fromJson(reader, ProgressFile::class.java) ?: ProgressFile()
                }
            }
        } catch (e: Exception) {
            AllDropsClient.LOGGER.error("Failed to load progress", e)
            data = ProgressFile()
        }
    }

    fun save() {
        try {
            Files.createDirectories(path.parent)
            Files.newBufferedWriter(path).use { writer ->
                gson.toJson(data, writer)
            }
        } catch (e: Exception) {
            AllDropsClient.LOGGER.error("Failed to save progress", e)
        }
    }

    fun setProfile(id: String) {
        activeProfile = id.ifBlank { "default" }
    }

    private fun profile(): ProfileProgress =
        data.profiles.getOrPut(activeProfile) { ProfileProgress() }

    /** @return true if this is the first time obtaining the item */
    fun markObtained(id: String): Boolean {
        val map = profile().obtained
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

    fun isObtained(id: String): Boolean = profile().obtained.containsKey(id)

    fun obtainedCount(): Int = profile().obtained.size

    fun get(id: String): ObtainedEntry? = profile().obtained[id]
}
