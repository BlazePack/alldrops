package com.blazepack.alldrops.progress

import com.blazepack.alldrops.AllDropsClient
import com.google.gson.GsonBuilder
import net.fabricmc.loader.api.FabricLoader
import java.nio.file.Files

data class HistoryEntry(
    val id: String = "",
    val name: String = "",
    val category: String = "",
    val rarity: String = "",
    val source: String = "",
    val at: Long = 0L,
    val estimatedValue: Double = 0.0,
)

data class HistoryFile(val entries: MutableList<HistoryEntry>? = null)

/**
 * Chronological rare-drop log (survives restarts).
 * Sample seed data is injected only when the file is empty — for GUI preview.
 */
object DropHistoryStore {
    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val path = FabricLoader.getInstance().configDir.resolve("alldrops/history.json")
    private val entries = mutableListOf<HistoryEntry>()

    init {
        load()
    }

    fun load() {
        entries.clear()
        try {
            if (Files.isRegularFile(path)) {
                Files.newBufferedReader(path).use { reader ->
                    val parsed = gson.fromJson(reader, HistoryFile::class.java)
                    parsed?.entries?.let { entries.addAll(it) }
                }
            } else {
                // First launch only — preview rows for the GUI
                seedSample()
            }
        } catch (e: Exception) {
            AllDropsClient.LOGGER.error("Failed to load drop history", e)
        }
    }

    fun save() {
        try {
            Files.createDirectories(path.parent)
            Files.newBufferedWriter(path).use { writer ->
                gson.toJson(HistoryFile(entries = entries.toMutableList()), writer)
            }
        } catch (e: Exception) {
            AllDropsClient.LOGGER.error("Failed to save drop history", e)
        }
    }

    fun record(entry: HistoryEntry) {
        entries.add(0, entry)
        // Cap log size
        while (entries.size > 2000) entries.removeLast()
        save()
    }

    fun all(): List<HistoryEntry> = entries.toList()

    fun recent(n: Int): List<HistoryEntry> = entries.take(n)

    fun clear() {
        entries.clear()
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
