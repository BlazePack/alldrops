package com.blazepack.alldrops.core

/**
 * Maps catalog ids (NEU internal names, e.g. `BABY_YETI;4`, `SMITE;6`) to the keys each
 * market API uses. Verified against live responses:
 * - Hypixel Bazaar products use plain ids, and `ENCHANTMENT_<NAME>_<LEVEL>` for enchanted books.
 * - Coflnet `/api/prices/neu` (lowest BIN for every auctionable item) is keyed by NEU ids directly.
 * - Coflnet `/api/item/price/<tag>` (recent sales) wants Hypixel tags: pets are `PET_<NAME>` filtered by
 *   `Rarity`; levelled items other than pets (runes, books) have no per-level filter, so they are skipped.
 */
object PriceIds {
    private val PET_TIERS = listOf("COMMON", "UNCOMMON", "RARE", "EPIC", "LEGENDARY", "MYTHIC")

    /** Bazaar product ids to try for a catalog id, in order. */
    fun bazaarCandidates(id: String, isBook: Boolean): List<String> {
        val base = id.substringBefore(';')
        val level = id.substringAfter(';', "")
        return buildList {
            if (isBook && level.isNotEmpty()) add("ENCHANTMENT_${base}_$level")
            add(id)
            if (level.isEmpty()) return@buildList
            add(base)
        }.distinct()
    }

    /**
     * Coflnet sales-history query (path + query string) for an auction item, or null when the
     * API cannot price this id precisely (levelled non-pet items).
     */
    fun coflnetSalesQuery(id: String, isPet: Boolean): String? {
        if (!id.contains(';')) return id
        if (!isPet) return null
        val base = id.substringBefore(';')
        val tier = id.substringAfter(';').toIntOrNull()?.let { PET_TIERS.getOrNull(it) } ?: return null
        return "PET_$base?Rarity=$tier"
    }
}
