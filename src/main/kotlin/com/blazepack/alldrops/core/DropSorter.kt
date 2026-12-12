package com.blazepack.alldrops.core

enum class SortDirection(val arrow: String) {
    ASCENDING("↑"),
    DESCENDING("↓"),
    ;

    fun flipped(): SortDirection = if (this == ASCENDING) DESCENDING else ASCENDING
}

/**
 * What a drop list can be ordered by. Each key has the direction a player usually
 * wants first (most valuable, newest, rarest), which is applied when the key is picked.
 */
enum class SortKey(val label: String, val defaultDirection: SortDirection) {
    NAME("Name", SortDirection.ASCENDING),
    RARITY("Rarity", SortDirection.DESCENDING),
    PRICE("Price", SortDirection.DESCENDING),
    COUNT("Count", SortDirection.DESCENDING),
    DATE("Date", SortDirection.DESCENDING),
    STATUS("Missing", SortDirection.ASCENDING),
    CATALOG("Catalog", SortDirection.ASCENDING),
    ;

    fun next(): SortKey = entries[(ordinal + 1) % entries.size]
    fun previous(): SortKey = entries[(ordinal - 1 + entries.size) % entries.size]

    companion object {
        fun parse(raw: String?): SortKey = entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NAME
    }
}

/** Immutable sort choice. Changing the key resets the direction to that key's default. */
data class SortSpec(
    val key: SortKey = SortKey.NAME,
    val direction: SortDirection = key.defaultDirection,
) {
    fun withKey(newKey: SortKey): SortSpec = SortSpec(newKey, newKey.defaultDirection)
    fun reversed(): SortSpec = copy(direction = direction.flipped())
    fun nextKey(): SortSpec = withKey(key.next())
    fun previousKey(): SortSpec = withKey(key.previous())

    val label: String get() = "${key.label} ${direction.arrow}"
}

/**
 * The values a drop is sorted by, captured once per item before sorting so the
 * comparator never touches stores or maps.
 *
 * @property price live price in coins; `null` (or <= 0) means unknown
 * @property obtainedAt epoch millis of first obtain; `null` means not obtained
 * @property catalogIndex position in the shipped catalog, used as the final tie-breaker
 */
data class DropSortFields(
    val name: String,
    val rarity: Rarity,
    val price: Double?,
    val count: Int,
    val obtainedAt: Long?,
    val catalogIndex: Int,
) {
    val obtained: Boolean get() = obtainedAt != null || count > 0
    internal val knownPrice: Double? get() = price?.takeIf { it > 0.0 && !it.isNaN() && !it.isInfinite() }
}

/**
 * Deterministic, stable drop sorting.
 *
 * Rules (documented in docs/SORTING.md):
 * - Each item's fields are extracted exactly once (decorate, sort, undecorate), so a sort of
 *   n drops costs n lookups plus O(n log n) comparisons.
 * - Items with no value for the key (unknown price, never obtained for DATE) always go last,
 *   whichever direction is chosen.
 * - Ties fall back to natural name order ("Rune 2" before "Rune 10"), then catalog order,
 *   so the result never depends on input order.
 */
object DropSorter {

    fun <T> sort(items: List<T>, spec: SortSpec, fields: (T) -> DropSortFields): List<T> {
        if (items.size < 2) return items.toList()
        val decorated = items.map { it to fields(it) }
        val cmp = comparator(spec)
        return decorated.sortedWith { a, b -> cmp.compare(a.second, b.second) }.map { it.first }
    }

    fun comparator(spec: SortSpec): Comparator<DropSortFields> {
        val desc = spec.direction == SortDirection.DESCENDING
        val primary: Comparator<DropSortFields> = when (spec.key) {
            SortKey.NAME -> directed(NAME_ORDER, desc)
            SortKey.RARITY -> directed(compareBy { it.rarity.ordinal }, desc)
            SortKey.PRICE -> missingLast({ it.knownPrice }, desc)
            SortKey.COUNT -> directed(compareBy { it.count.coerceAtLeast(0) }, desc)
            SortKey.DATE -> missingLast({ it.obtainedAt }, desc)
            // Ascending = missing items first, the "what do I still need" view.
            SortKey.STATUS -> directed(compareBy { it.obtained }, desc)
            SortKey.CATALOG -> directed(compareBy { it.catalogIndex }, desc)
        }
        return primary.then(NAME_ORDER).then(compareBy { it.catalogIndex })
    }

    private fun directed(c: Comparator<DropSortFields>, desc: Boolean) = if (desc) c.reversed() else c

    /** Orders by a nullable value; nulls are placed after every non-null value in both directions. */
    private fun <V : Comparable<V>> missingLast(value: (DropSortFields) -> V?, desc: Boolean) =
        Comparator<DropSortFields> { a, b ->
            val va = value(a)
            val vb = value(b)
            when {
                va == null && vb == null -> 0
                va == null -> 1
                vb == null -> -1
                desc -> vb.compareTo(va)
                else -> va.compareTo(vb)
            }
        }

    private val NAME_ORDER: Comparator<DropSortFields> = Comparator { a, b -> NaturalOrder.compare(a.name, b.name) }
}

/**
 * Case-insensitive "natural" string order: runs of digits compare by numeric value,
 * so "Baby Yeti 4" sorts before "Baby Yeti 10".
 */
object NaturalOrder : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                val si = i
                val sj = j
                while (i < a.length && a[i].isDigit()) i++
                while (j < b.length && b[j].isDigit()) j++
                val na = a.substring(si, i).trimStart('0')
                val nb = b.substring(sj, j).trimStart('0')
                if (na.length != nb.length) return na.length - nb.length
                val c = na.compareTo(nb)
                if (c != 0) return c
            } else {
                val c = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (c != 0) return c
                i++
                j++
            }
        }
        val rest = (a.length - i) - (b.length - j)
        return if (rest != 0) rest else a.compareTo(b)
    }
}
