package com.blazepack.alldrops.progress

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.core.SafeFiles
import com.blazepack.alldrops.core.SortDirection
import com.blazepack.alldrops.core.SortKey
import com.blazepack.alldrops.core.SortSpec
import com.google.gson.GsonBuilder
import net.fabricmc.loader.api.FabricLoader

data class ModSettings(
    var trackingEnabled: Boolean = true,
    var notificationsEnabled: Boolean = true,
    var soundEnabled: Boolean = true,
    /** Unused since sample history was removed; kept so older settings files still parse. */
    var showSampleHistory: Boolean = false,
    /** Persisted drop-grid sort (stored as enum names so old/new files stay readable). */
    var sortKey: String? = SortKey.NAME.name,
    var sortDirection: String? = null,
    /** Acquisition History lists records one by one up to this many, then groups them. */
    var historyGroupThreshold: Int = com.blazepack.alldrops.core.AcquisitionGroups.DEFAULT_THRESHOLD,
) {
    val sortSpec: SortSpec
        get() {
            val key = SortKey.parse(sortKey)
            val dir = SortDirection.entries.firstOrNull { it.name == sortDirection } ?: key.defaultDirection
            return SortSpec(key, dir)
        }
}

object SettingsStore {
    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val path = FabricLoader.getInstance().configDir.resolve("alldrops/settings.json")
    var settings: ModSettings = ModSettings()
        private set

    init {
        load()
    }

    fun load() {
        settings = when (val read = SafeFiles.read(path)) {
            SafeFiles.ReadResult.Missing -> ModSettings()
            is SafeFiles.ReadResult.Failed -> {
                AllDropsClient.LOGGER.error("Failed to read settings; using defaults", read.error)
                ModSettings()
            }
            is SafeFiles.ReadResult.Ok -> try {
                gson.fromJson(read.text, ModSettings::class.java) ?: ModSettings()
            } catch (e: Exception) {
                SafeFiles.backupCorrupt(path)
                AllDropsClient.LOGGER.error("settings.json is corrupt; backed up and using defaults", e)
                ModSettings()
            }
        }
    }

    fun save() {
        try {
            SafeFiles.writeAtomic(path, gson.toJson(settings))
        } catch (e: Exception) {
            AllDropsClient.LOGGER.error("Failed to save settings", e)
        }
    }

    fun update(block: ModSettings.() -> Unit) {
        settings.block()
        save()
    }

    fun setSort(spec: SortSpec) = update {
        sortKey = spec.key.name
        sortDirection = spec.direction.name
    }
}
