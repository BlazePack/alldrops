package com.blazepack.alldrops.progress

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.core.SafeFiles
import com.blazepack.alldrops.core.SaveFormat
import com.google.gson.GsonBuilder
import net.fabricmc.loader.api.FabricLoader

data class HistoryEntry(
    val id: String = "",
    val name: String = "",
    val category: String = "",
    val rarity: String = "",
    /** Where it came from, as shown ("Master Mode Floor 5", "Voidgloom Seraph IV", "Unknown source"). */
    val source: String = "",
    val at: Long = 0L,
    val estimatedValue: Double = 0.0,
    /** Stable grouping key from [com.blazepack.alldrops.core.AcquisitionSource]; empty for rows saved before source tracking. */
    val sourceKey: String = "",
    /** How it was detected: reward_chest, dungeon_chest, magic_find, dye_wow, pet_drop, rare_crop. */
    val method: String = "",
    /** SkyBlock profile id; empty for rows saved before profile detection. */
    val profile: String = "",
)

data class HistoryFile(
    /** Save format version, see [com.blazepack.alldrops.core.SaveFormat]; missing in old files. */
    val version: Int? = null,
    val entries: MutableList<HistoryEntry?>? = null,
)

/** Gson can put explicit JSON nulls into non-null Kotlin fields; repair them after parsing. */
@Suppress("SENSELESS_COMPARISON", "USELESS_ELVIS")
private fun HistoryEntry.sanitized(): HistoryEntry? {
    val safeId = (id ?: "").trim()
    if (safeId.isEmpty()) return null
    return HistoryEntry(
        id = safeId,
        name = (name ?: "").ifBlank { safeId },
        category = (category ?: "").ifBlank { "misc" },
        rarity = rarity ?: "",
        source = source ?: "",
        at = at.coerceAtLeast(0L),
        estimatedValue = estimatedValue.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
        sourceKey = sourceKey ?: "",
        method = method ?: "",
        profile = profile ?: "",
    )
}

/**
 * Chronological rare-drop log (survives restarts), newest first. It is also the record of where
 * each drop came from, which the details view groups into the "Acquisition History" table.
 */
object DropHistoryStore {
    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val path = FabricLoader.getInstance().configDir.resolve("alldrops/history.json")
    private val entries = mutableListOf<HistoryEntry>()

    /** Bumped on every change so GUI caches can refresh. */
    @Volatile
    var revision: Long = 0L
        private set

    @Volatile
    var loadProblem: String? = null
        private set

    init {
        load()
    }

    fun load() {
        entries.clear()
        loadProblem = null
        when (val read = SafeFiles.read(path)) {
            // First launch only — preview rows for the GUI, if the player wants them
            SafeFiles.ReadResult.Missing -> Unit
            is SafeFiles.ReadResult.Failed -> fail("could not read history.json", read.error)
            is SafeFiles.ReadResult.Ok -> try {
                val parsed = gson.fromJson(read.text, HistoryFile::class.java)
                if (SaveFormat.check(parsed?.version) == SaveFormat.Check.NEWER) {
                    val backup = SaveFormat.backupNewer(path, parsed!!.version!!)
                    loadProblem = "history.json is from a newer AllDrops" + (backup?.let { "; copy kept as ${it.fileName}" } ?: "")
                    AllDropsClient.LOGGER.warn(loadProblem)
                }
                parsed?.entries?.forEach { raw -> raw?.sanitized()?.let(entries::add) }
                purgeSampleRows()
            } catch (e: Exception) {
                fail("history.json is corrupt", e)
            }
        }
        revision++
    }

    private fun fail(what: String, e: Exception) {
        val backup = SafeFiles.backupCorrupt(path)
        loadProblem = if (backup != null) "$what; backed up to ${backup.fileName}" else what
        AllDropsClient.LOGGER.error("Failed to load drop history ({}); starting empty", loadProblem, e)
        entries.clear()
    }

    fun save() {
        try {
            SafeFiles.writeAtomic(path, gson.toJson(HistoryFile(version = SaveFormat.CURRENT, entries = entries.toMutableList<HistoryEntry?>())))
        } catch (e: Exception) {
            AllDropsClient.LOGGER.error("Failed to save drop history", e)
        }
    }

    /** Rewrites history rows saved under old, wrong catalog ids. */
    fun migrateIds(renamed: Map<String, String>) {
        if (renamed.isEmpty()) return
        var moved = 0
        for (i in entries.indices) {
            val new = renamed[entries[i].id] ?: continue
            entries[i] = entries[i].copy(id = new)
            moved++
        }
        if (moved > 0) {
            revision++
            save()
        }
    }

    fun record(entry: HistoryEntry) {
        entries.add(0, entry)
        // Rare drops are rare: 20k rows is years of play, and keeps the source breakdown complete.
        while (entries.size > MAX_ROWS) entries.removeAt(entries.lastIndex)
        revision++
        save()
    }

    /** Rows for the active SkyBlock profile (rows without a profile count as "default"). */
    fun all(): List<HistoryEntry> {
        val p = ProgressStore.activeProfileId
        return entries.filter { it.profile == p || (it.profile.isEmpty() && p == ProgressStore.DEFAULT) }
    }

    fun forItem(id: String): List<HistoryEntry> = all().filter { it.id == id }

    /** Gives rows saved before profile detection to the first detected profile. */
    fun assignLegacyRows(profile: String) {
        var n = 0
        for (i in entries.indices) {
            if (entries[i].profile.isEmpty()) {
                entries[i] = entries[i].copy(profile = profile)
                n++
            }
        }
        if (n > 0) {
            revision++
            save()
        }
    }

    /** Deletes one row (matched exactly). @return true if a row was removed */
    fun remove(row: HistoryEntry): Boolean {
        val i = entries.indexOf(row)
        if (i < 0) return false
        entries.removeAt(i)
        revision++
        save()
        return true
    }

    private const val MAX_ROWS = 20_000

    fun recent(n: Int): List<HistoryEntry> = all().take(n)

    fun clear() {
        entries.clear()
        revision++
        save()
    }

    fun totalEstimatedValue(): Double = all().sumOf { it.estimatedValue }

    /**
     * Earlier versions wrote 8 made-up preview rows (with made-up prices) into an empty history.
     * They are not real drops, so they are removed by matching their exact id/source/value.
     */
    private fun purgeSampleRows() {
        val sample = setOf(
            Triple("JUDGEMENT_CORE", "Voidgloom Seraph", 185_000_000.0),
            Triple("OVERFLUX_CAPACITOR", "Sven Packmaster", 42_000_000.0),
            Triple("DYE_BYZANTIUM", "Voidgloom Seraph", 95_000_000.0),
            Triple("SCYTHE_BLADE", "Revenant Horror", 8_500_000.0),
            Triple("CROPIE", "Rare Crop", 120_000.0),
            Triple("MINOS_RELIC", "Mythological Ritual", 55_000_000.0),
            Triple("RADIOACTIVE_VIAL", "Lord Jawbus", 120_000_000.0),
            Triple("DIGESTED_MOSQUITO", "Tarantula Broodfather", 35_000_000.0),
        )
        val before = entries.size
        entries.removeAll { it.sourceKey.isEmpty() && Triple(it.id, it.source, it.estimatedValue) in sample }
        if (entries.size != before) {
            AllDropsClient.LOGGER.info("Removed {} sample preview rows from drop history", before - entries.size)
            save()
        }
    }
}
