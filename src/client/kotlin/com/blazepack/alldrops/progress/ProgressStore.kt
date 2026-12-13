package com.blazepack.alldrops.progress

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.core.SafeFiles
import com.blazepack.alldrops.core.SaveFormat
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import net.fabricmc.loader.api.FabricLoader

data class ObtainedEntry(val at: Long = 0L, var count: Int = 1)

data class ProfileProgress(val obtained: MutableMap<String, ObtainedEntry?>? = null)

data class ProgressFile(
    /** Save format version, see [com.blazepack.alldrops.core.SaveFormat]; missing in old files. */
    val version: Int? = null,
    val profiles: MutableMap<String, ProfileProgress?>? = null,
    /** Last SkyBlock profile seen, so the book opens on it even before you join SkyBlock. */
    val activeProfile: String? = null,
    /** Profile id -> name ("Apple"), from Hypixel's join messages. */
    val profileNames: MutableMap<String, String?>? = null,
)

/**
 * Collection progress per SkyBlock profile. The profile comes from Hypixel's "Profile ID: …"
 * chat line when you join SkyBlock (see [com.blazepack.alldrops.core.ProfileChat]); before the
 * first one is seen everything lives under "default", which moves to the first real profile.
 *
 * Saves are atomic, and an unreadable progress.json is backed up before the store
 * starts empty, so a bad file can never be silently overwritten by the next drop.
 */
object ProgressStore {
    private val gson: Gson = GsonBuilder().setPrettyPrinting().create()
    private val path = FabricLoader.getInstance().configDir.resolve("alldrops/progress.json")
    private var profiles: MutableMap<String, MutableMap<String, ObtainedEntry>> = linkedMapOf()
    private var activeProfile = DEFAULT
    private val profileNames = linkedMapOf<String, String>()
    const val DEFAULT = "default"

    val activeProfileId: String get() = activeProfile
    val activeProfileName: String? get() = profileNames[activeProfile]

    /** Bumped on every change; GUI caches compare it to know when to re-sort. */
    @Volatile
    var revision: Long = 0L
        private set

    /** Set when the last load failed; shown in Settings so the player knows a backup exists. */
    @Volatile
    var loadProblem: String? = null
        private set

    init {
        load()
    }

    fun load() {
        loadProblem = null
        profiles = linkedMapOf()
        profileNames.clear()
        activeProfile = DEFAULT
        when (val read = SafeFiles.read(path)) {
            SafeFiles.ReadResult.Missing -> Unit
            is SafeFiles.ReadResult.Failed -> fail("could not read progress.json", read.error)
            is SafeFiles.ReadResult.Ok -> try {
                val parsed = gson.fromJson(read.text, ProgressFile::class.java)
                checkVersion(parsed?.version)
                parsed?.profiles?.forEach { (profileId, progress) ->
                    if (profileId.isNullOrBlank()) return@forEach
                    val map = linkedMapOf<String, ObtainedEntry>()
                    progress?.obtained?.forEach { (itemId, entry) ->
                        if (itemId.isNullOrBlank() || entry == null) return@forEach
                        map[itemId] = ObtainedEntry(at = entry.at.coerceAtLeast(0L), count = entry.count.coerceAtLeast(1))
                    }
                    profiles[profileId] = map
                }
                parsed?.profileNames?.forEach { (k, v) -> if (!k.isNullOrBlank() && !v.isNullOrBlank()) profileNames[k] = v }
                activeProfile = parsed?.activeProfile?.takeIf { it.isNotBlank() } ?: DEFAULT
            } catch (e: Exception) {
                fail("progress.json is corrupt", e)
            }
        }
        revision++
    }

    /** A file from a newer AllDrops may hold data this version would drop on save: keep a copy. */
    private fun checkVersion(found: Int?) {
        if (SaveFormat.check(found) != SaveFormat.Check.NEWER) return
        val backup = SaveFormat.backupNewer(path, found!!)
        loadProblem = "progress.json is from a newer AllDrops" + (backup?.let { "; copy kept as ${it.fileName}" } ?: "")
        AllDropsClient.LOGGER.warn(loadProblem)
    }

    private fun fail(what: String, e: Exception) {
        val backup = SafeFiles.backupCorrupt(path)
        loadProblem = if (backup != null) "$what; backed up to ${backup.fileName}" else what
        AllDropsClient.LOGGER.error("Failed to load progress ({}); starting empty", loadProblem, e)
        profiles = linkedMapOf()
    }

    fun save() {
        try {
            val out = ProgressFile(
                version = SaveFormat.CURRENT,
                profiles = profiles.mapValues { (_, obtained) ->
                    ProfileProgress(obtained = obtained.toMutableMap<String, ObtainedEntry?>())
                }.toMutableMap<String, ProfileProgress?>(),
                activeProfile = activeProfile,
                profileNames = profileNames.toMutableMap<String, String?>(),
            )
            SafeFiles.writeAtomic(path, gson.toJson(out))
        } catch (e: Exception) {
            AllDropsClient.LOGGER.error("Failed to save progress", e)
        }
    }

    /**
     * Switches to the SkyBlock profile [id]. The first time a real profile is seen, progress
     * collected under "default" (before profile detection existed) moves to it, and so do
     * history rows without a profile.
     */
    fun switchProfile(id: String) {
        val target = id.ifBlank { DEFAULT }
        if (target == activeProfile) return
        val legacy = profiles[DEFAULT]
        val firstRealProfile = profiles.keys.none { it != DEFAULT && profiles[it]?.isNotEmpty() == true }
        if (target != DEFAULT && firstRealProfile && !legacy.isNullOrEmpty() && profiles[target].isNullOrEmpty()) {
            profiles[target] = legacy
            profiles.remove(DEFAULT)
            DropHistoryStore.assignLegacyRows(target)
            AllDropsClient.LOGGER.info("Moved {} items collected before profile detection to profile {}", legacy.size, target)
        } else if (target != DEFAULT && firstRealProfile) {
            DropHistoryStore.assignLegacyRows(target)
        }
        activeProfile = target
        AllDropsClient.LOGGER.info("SkyBlock profile: {}", profileNames[target] ?: target)
        revision++
        save()
    }

    fun nameProfile(name: String) {
        if (activeProfile == DEFAULT || profileNames[activeProfile] == name) return
        profileNames[activeProfile] = name
        save()
    }

    private fun obtainedMap(): MutableMap<String, ObtainedEntry> =
        profiles.getOrPut(activeProfile) { linkedMapOf() }

    /** @return true if this is the first time obtaining the item */
    fun markObtained(id: String): Boolean {
        if (id.isBlank()) return false
        val map = obtainedMap()
        val existing = map[id]
        val first = if (existing == null) {
            map[id] = ObtainedEntry(at = System.currentTimeMillis(), count = 1)
            true
        } else {
            existing.count += 1
            false
        }
        revision++
        save()
        return first
    }

    /**
     * Manual override from the GUI (right-click a card) for drops chat detection cannot see,
     * such as dungeon chest loot. Obtained → removed; missing → obtained once.
     * @return true if the item is obtained after the toggle
     */
    /** Takes one off the item's count (a deleted history row); removes it at zero. */
    fun removeOne(id: String) {
        val map = obtainedMap()
        val e = map[id] ?: return
        if (e.count > 1) e.count-- else map.remove(id)
        revision++
        save()
    }

    fun toggleManual(id: String): Boolean {
        if (id.isBlank()) return false
        val map = obtainedMap()
        val nowObtained = if (map.remove(id) != null) {
            false
        } else {
            map[id] = ObtainedEntry(at = System.currentTimeMillis(), count = 1)
            true
        }
        revision++
        save()
        return nowObtained
    }

    /**
     * Moves progress saved under old, wrong catalog ids (e.g. GHOSTLY_BOOTS) to the real id
     * (GHOST_BOOTS), merging counts. Runs at startup; saves only if something moved.
     */
    fun migrateIds(renamed: Map<String, String>) {
        if (renamed.isEmpty()) return
        var moved = 0
        for (map in profiles.values) {
            for ((old, new) in renamed) {
                val entry = map.remove(old) ?: continue
                val existing = map[new]
                map[new] = if (existing == null) entry else ObtainedEntry(
                    at = minOf(existing.at, entry.at).takeIf { it > 0 } ?: maxOf(existing.at, entry.at),
                    count = existing.count + entry.count,
                )
                moved++
            }
        }
        if (moved > 0) {
            AllDropsClient.LOGGER.info("Migrated {} progress entries to corrected item ids", moved)
            revision++
            save()
        }
    }

    fun isObtained(id: String): Boolean = obtainedMap().containsKey(id)

    fun obtainedCount(): Int = obtainedMap().size

    fun get(id: String): ObtainedEntry? = obtainedMap()[id]

    /** Wipe all obtained marks for every profile. */
    fun clearAll() {
        profiles.clear()
        revision++
        save()
    }
}
