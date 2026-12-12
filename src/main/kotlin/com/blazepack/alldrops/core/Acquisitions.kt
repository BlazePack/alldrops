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

/** One acquisition as the detail view lists it. [detail] is extra text such as the chest tier. */
data class AcquisitionEntry(
    val sourceKey: String,
    val sourceLabel: String,
    val at: Long,
    val detail: String? = null,
    val method: String = "",
)

/** A bucket of acquisitions (one source, or one play session), newest record first. */
data class AcquisitionGroup(
    val key: String,
    val label: String,
    val records: List<AcquisitionEntry>,
) {
    val count: Int get() = records.size
    val lastAt: Long get() = records.firstOrNull()?.at ?: 0L
}

/**
 * What the detail view shows for one item: either every record (few acquisitions) or groups
 * that each still hold their records (many acquisitions). Records are never merged or dropped,
 * so `groups.sumOf { count } == records.size` always holds.
 */
data class AcquisitionView(
    /** All records, newest first, exact duplicates removed. */
    val records: List<AcquisitionEntry>,
    /** Non-empty only when [grouped]. */
    val groups: List<AcquisitionGroup>,
    val grouped: Boolean,
    val mode: AcquisitionGroups.Mode,
    /** Collection count not backed by a record (marked by hand or obtained before tracking). */
    val unrecorded: Int,
)

/**
 * Adaptive grouping for the "Acquisition History" section. Data-driven: the mode comes from how
 * the item is obtained ([modeFor]) and the switch point from a setting, nothing per item.
 * - [Mode.SOURCE]: one group per source key (dungeon floor + mode, slayer + tier, area, …).
 * - [Mode.SESSION]: one group per play session (records less than [sessionGapMs] apart), for
 *   event items like Diana's, where "which event night" matters more than the source.
 */
object AcquisitionGroups {
    enum class Mode { SOURCE, SESSION }

    const val UNKNOWN_KEY = "unknown"
    const val UNKNOWN_LABEL = "Unknown source"
    const val DEFAULT_THRESHOLD = 10
    const val DEFAULT_SESSION_GAP_MS = 3 * 60 * 60 * 1000L

    /** Event-style categories group by session; everything else by source. */
    fun modeFor(category: String): Mode = when (category.lowercase()) {
        "diana", "events" -> Mode.SESSION
        else -> Mode.SOURCE
    }

    /**
     * @param threshold records shown one by one up to this many; above it they are grouped
     * @param collectionCount the item's obtained count, to report how many have no record
     * @param dayLabel formats a session's start time ("Oct 12"); injected so this stays pure
     */
    fun build(
        records: List<AcquisitionEntry>,
        mode: Mode,
        threshold: Int,
        collectionCount: Int,
        sessionPrefix: String = "Session",
        sessionGapMs: Long = DEFAULT_SESSION_GAP_MS,
        dayLabel: (Long) -> String = { it.toString() },
    ): AcquisitionView {
        val sorted = records
            .distinctBy { Triple(it.at, it.sourceKey, it.detail) }
            .sortedByDescending { it.at }
        val unrecorded = (collectionCount - sorted.size).coerceAtLeast(0)
        if (sorted.size <= threshold.coerceAtLeast(1)) {
            return AcquisitionView(sorted, emptyList(), grouped = false, mode = mode, unrecorded = unrecorded)
        }
        val groups = when (mode) {
            Mode.SOURCE -> bySource(sorted)
            Mode.SESSION -> bySession(sorted, sessionGapMs, sessionPrefix, dayLabel)
        }
        return AcquisitionView(sorted, groups, grouped = true, mode = mode, unrecorded = unrecorded)
    }

    private fun bySource(sorted: List<AcquisitionEntry>): List<AcquisitionGroup> =
        sorted.groupBy { it.sourceKey.ifBlank { UNKNOWN_KEY } }
            .map { (key, rows) ->
                val label = if (key == UNKNOWN_KEY) UNKNOWN_LABEL else rows.first().sourceLabel.ifBlank { UNKNOWN_LABEL }
                AcquisitionGroup(key, label, rows)
            }
            .sortedWith(compareByDescending<AcquisitionGroup> { it.count }.thenByDescending { it.lastAt })

    /** Sessions newest first; [sorted] is newest first, so walk it oldest first to open sessions in order. */
    private fun bySession(
        sorted: List<AcquisitionEntry>,
        gapMs: Long,
        prefix: String,
        dayLabel: (Long) -> String,
    ): List<AcquisitionGroup> {
        val sessions = ArrayList<MutableList<AcquisitionEntry>>()
        for (r in sorted.asReversed()) {
            val current = sessions.lastOrNull()
            if (current != null && r.at - current.last().at <= gapMs) current += r else sessions += mutableListOf(r)
        }
        val perDay = HashMap<String, Int>()
        val labelled = sessions.map { s ->
            val day = dayLabel(s.first().at)
            val n = (perDay[day] ?: 0) + 1
            perDay[day] = n
            Triple(s, day, n)
        }
        return labelled.map { (s, day, n) ->
            val many = (perDay[day] ?: 1) > 1
            AcquisitionGroup("session:${s.first().at}", "$prefix · $day" + if (many) " (#$n)" else "", s.asReversed().toList())
        }.asReversed()
    }
}
