package com.blazepack.alldrops.core

/**
 * Local, typo-tolerant search over the item catalog. Pure Kotlin so it is unit tested;
 * the GUI builds one index at startup and queries it on every keystroke (no network).
 *
 * Ranking, best first: exact name, name prefix, every query word starts a name word,
 * substring, alias / id match, group match (category or subgroup words such as "dye" or
 * "floor 7"), then fuzzy matches where each query word is within a small edit distance of a
 * name word ("necorn" → "Necron", "recomb" → "Recombobulator 3000").
 */
class ItemSearch<T>(items: List<Doc<T>>) {

    /** One searchable item. [groups] are category / subgroup labels, [aliases] alternate names. */
    data class Doc<T>(
        val value: T,
        val name: String,
        val id: String = "",
        val aliases: List<String> = emptyList(),
        val groups: List<String> = emptyList(),
    )

    data class Hit<T>(val value: T, val name: String, val score: Int)

    private class Indexed<T>(
        val doc: Doc<T>,
        val name: String,
        val nameWords: List<String>,
        val aliasKeys: List<String>,
        val aliasWords: List<String>,
        val idKey: String,
        val groupWords: List<String>,
        val groupKeys: List<String>,
    )

    private val index: List<Indexed<T>> = items.map { d ->
        val name = normalize(d.name)
        val aliases = d.aliases.map(::normalize).filter { it.isNotEmpty() }
        Indexed(
            doc = d,
            name = name,
            nameWords = words(name),
            aliasKeys = aliases,
            aliasWords = aliases.flatMap(::words),
            idKey = normalize(d.id.replace('_', ' ').replace(';', ' ')),
            groupWords = d.groups.flatMap { words(normalize(it)) },
            groupKeys = d.groups.map(::normalize),
        )
    }

    fun search(query: String, limit: Int = 50): List<Hit<T>> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        val qWords = words(q)
        return index.asSequence()
            .mapNotNull { ix -> score(ix, q, qWords)?.let { Hit(ix.doc.value, ix.doc.name, it) } }
            .sortedWith(compareByDescending<Hit<T>> { it.score }.thenBy { it.name.length }.thenBy { it.name })
            .take(limit)
            .toList()
    }

    private fun score(ix: Indexed<T>, q: String, qWords: List<String>): Int? {
        val name = ix.name
        return when {
            name == q -> 1000
            name.startsWith(q) -> 900
            qWords.all { w -> ix.nameWords.any { it.startsWith(w) } } -> 800
            name.contains(q) -> 700
            ix.aliasKeys.any { it == q || it.startsWith(q) || it.contains(q) } -> 650
            qWords.all { w -> ix.aliasWords.any { it.startsWith(w) } } -> 620
            ix.idKey.contains(q) -> 600
            ix.groupKeys.any { it.contains(q) } -> 500
            // "necron dye", "f7 handle": every word matches the name or a group label.
            qWords.all { w -> ix.nameWords.any { it.startsWith(w) } || ix.groupWords.any { it.startsWith(w) || it == w } } -> 450
            else -> fuzzy(ix, qWords)
        }
    }

    /** Every query word must be close to some name / alias / group word. Score drops with total distance. */
    private fun fuzzy(ix: Indexed<T>, qWords: List<String>): Int? {
        var total = 0
        for (w in qWords) {
            val allowed = allowedTypos(w)
            if (allowed == 0) return null
            val best = (ix.nameWords + ix.aliasWords + ix.groupWords).minOfOrNull { candidate ->
                // Compare against the candidate's prefix too, so a misspelt prefix still finds long words.
                minOf(distance(w, candidate), distance(w, candidate.take(w.length)) + 1)
            } ?: return null
            if (best > allowed) return null
            total += best
        }
        return 300 - total * 40
    }

    companion object {
        private val NON_WORD = Regex("[^a-z0-9]+")

        /** Lower case, strips § colour codes and punctuation, collapses spaces ("Gold'n" → "gold n"). */
        fun normalize(s: String): String =
            s.replace(Regex("§."), "").lowercase().replace("'", "").replace(NON_WORD, " ").trim()

        fun words(s: String): List<String> = s.split(' ').filter { it.isNotEmpty() }

        /** Short words must match exactly; longer words tolerate one or two typos. */
        fun allowedTypos(word: String): Int = when {
            word.length <= 3 -> 0
            word.length <= 6 -> 1
            else -> 2
        }

        /** Optimal string alignment distance (Levenshtein + adjacent transpositions). */
        fun distance(a: String, b: String): Int {
            if (a == b) return 0
            if (a.isEmpty()) return b.length
            if (b.isEmpty()) return a.length
            val d = Array(a.length + 1) { IntArray(b.length + 1) }
            for (i in 0..a.length) d[i][0] = i
            for (j in 0..b.length) d[0][j] = j
            for (i in 1..a.length) {
                for (j in 1..b.length) {
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    var v = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
                    if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) v = minOf(v, d[i - 2][j - 2] + 1)
                    d[i][j] = v
                }
            }
            return d[a.length][b.length]
        }
    }
}
