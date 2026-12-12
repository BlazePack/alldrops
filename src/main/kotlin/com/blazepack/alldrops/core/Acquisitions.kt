package com.blazepack.alldrops.core

/** One recorded acquisition, reduced to what the breakdown needs. */
data class AcquisitionRecord(val itemId: String, val sourceKey: String, val sourceLabel: String, val at: Long)

/** One row of an item's "Acquisition History" table. */
data class SourceShare(val key: String, val label: String, val count: Int, val percent: Double)

object AcquisitionBreakdown {
    /**
     * Groups [records] by source, biggest first. If the collection count ([total]) is higher than
     * the records we have (drops marked by hand, or obtained before source tracking existed), the
     * difference is shown as its own row instead of being spread over real sources.
     */
    fun of(records: List<AcquisitionRecord>, total: Int = records.size): List<SourceShare> {
        val grouped = records.groupBy { it.sourceKey }
            .map { (key, rows) -> Triple(key, rows.first().sourceLabel, rows.size) }
            .toMutableList()
        val untracked = total - records.size
        if (untracked > 0) grouped += Triple(UNTRACKED_KEY, UNTRACKED_LABEL, untracked)
        val sum = grouped.sumOf { it.third }
        if (sum == 0) return emptyList()
        return grouped
            .sortedWith(compareByDescending<Triple<String, String, Int>> { it.third }.thenBy { it.second })
            .map { (key, label, n) -> SourceShare(key, label, n, n * 100.0 / sum) }
    }

    const val UNTRACKED_KEY = "untracked"
    const val UNTRACKED_LABEL = "Not recorded (manual or before tracking)"
}

/**
 * Drops the second copy of the same acquisition. Hypixel can show the same drop twice (e.g. a
 * "RARE DROP!" and a "RARE REWARD!" line for one chest item, or a repeated packet on lag), so a
 * repeat of the same item from the same source inside [windowMs] is ignored.
 */
class DedupeWindow(private val windowMs: Long = 2_000L) {
    private val lastSeen = HashMap<String, Long>()

    /** True if this acquisition is new and should be recorded. */
    fun accept(itemId: String, sourceKey: String, now: Long): Boolean {
        lastSeen.entries.removeIf { now - it.value > windowMs * 10 }
        val key = "$itemId|$sourceKey"
        val prev = lastSeen[key]
        lastSeen[key] = now
        return prev == null || now - prev > windowMs
    }
}
