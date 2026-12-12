package com.blazepack.alldrops.progress

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.core.SafeFiles
import com.google.gson.GsonBuilder
import net.fabricmc.loader.api.FabricLoader

data class HistoryEntry(
    val id: String = "",
    val name: String = "",
    val category: String = "",
    val rarity: String = "",
    val source: String = "",
    val at: Long = 0L,
    val estimatedValue: Double = 0.0,
)

data class HistoryFile(val entries: MutableList<HistoryEntry?>? = null)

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
    )
}

/**
 * Chronological rare-drop log (survives restarts).
 * Sample seed data is injected only when the file is empty — for GUI preview.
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
            SafeFiles.ReadResult.Missing -> if (SettingsStore.settings.showSampleHistory) seedSample()
            is SafeFiles.ReadResult.Failed -> fail("could not read history.json", read.error)
            is SafeFiles.ReadResult.Ok -> try {
                val parsed = gson.fromJson(read.text, HistoryFile::class.java)
                parsed?.entries?.forEach { raw -> raw?.sanitized()?.let(entries::add) }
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
            SafeFiles.writeAtomic(path, gson.toJson(HistoryFile(entries = entries.toMutableList<HistoryEntry?>())))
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
        // Cap log size
        while (entries.size > 2000) entries.removeAt(entries.lastIndex)
        revision++
        save()
    }

    fun all(): List<HistoryEntry> = entries.toList()

    fun recent(n: Int): List<HistoryEntry> = entries.take(n)

    fun clear() {
        entries.clear()
        revision++
        save()
    }

    fun totalEstimatedValue(): Double = entries.sumOf { it.estimatedValue }

    private fun seedSample() {
        val now = System.currentTimeMillis()
        val day = 86_400_000L
        listOf(
            HistoryEntry("JUDGEMENT_CORE", "Judgement Core", "slayers", "LEGENDARY", "Voidgloom Seraph", now - day * 2, 185_000_000.0),
            HistoryEntry("OVERFLUX_CAPACITOR", "Overflux Capacitor", "slayers", "EPIC", "Sven Packmaster", now - day * 5, 42_000_000.0),
            HistoryEntry("DYE_BYZANTIUM", "Byzantium Dye", "dyes", "LEGENDARY", "Voidgloom Seraph", now - day * 8, 95_000_000.0),
            HistoryEntry("SCYTHE_BLADE", "Scythe Blade", "slayers", "LEGENDARY", "Revenant Horror", now - day * 12, 8_500_000.0),
            HistoryEntry("CROPIE", "Cropie", "farming", "UNCOMMON", "Rare Crop", now - day * 1, 120_000.0),
            HistoryEntry("MINOS_RELIC", "Minos Relic", "diana", "EPIC", "Mythological Ritual", now - day * 3, 55_000_000.0),
            HistoryEntry("RADIOACTIVE_VIAL", "Radioactive Vial", "fishing", "LEGENDARY", "Lord Jawbus", now - day * 15, 120_000_000.0),
            HistoryEntry("DIGESTED_MOSQUITO", "Digested Mosquito", "slayers", "LEGENDARY", "Tarantula Broodfather", now - day * 20, 35_000_000.0),
        ).forEach { entries.add(it) }
        save()
        AllDropsClient.LOGGER.info("Seeded sample drop history ({} entries) for GUI preview", entries.size)
    }
}
