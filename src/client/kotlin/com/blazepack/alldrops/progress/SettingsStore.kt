package com.blazepack.alldrops.progress

import com.blazepack.alldrops.AllDropsClient
import com.google.gson.GsonBuilder
import net.fabricmc.loader.api.FabricLoader
import java.nio.file.Files

data class ModSettings(
    var trackingEnabled: Boolean = true,
    var notificationsEnabled: Boolean = true,
    var soundEnabled: Boolean = true,
    var showSampleHistory: Boolean = true,
)

object SettingsStore {
    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val path = FabricLoader.getInstance().configDir.resolve("alldrops/settings.json")
    var settings: ModSettings = ModSettings()
        private set

    init {
        load()
    }

    fun load() {
        try {
            if (Files.isRegularFile(path)) {
                Files.newBufferedReader(path).use { reader ->
                    settings = gson.fromJson(reader, ModSettings::class.java) ?: ModSettings()
                }
            }
        } catch (e: Exception) {
            AllDropsClient.LOGGER.error("Failed to load settings", e)
            settings = ModSettings()
        }
    }

    fun save() {
        try {
            Files.createDirectories(path.parent)
            Files.newBufferedWriter(path).use { writer ->
                gson.toJson(settings, writer)
            }
        } catch (e: Exception) {
            AllDropsClient.LOGGER.error("Failed to save settings", e)
        }
    }

    fun update(block: ModSettings.() -> Unit) {
        settings.block()
        save()
    }
}
