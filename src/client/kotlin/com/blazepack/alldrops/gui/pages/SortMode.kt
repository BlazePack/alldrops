package com.blazepack.alldrops.gui.pages

import com.blazepack.alldrops.catalog.DropEntry
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore

enum class SortMode(val label: String) {
    NAME("Name"),
    DATE_NEW("Newest"),
    DATE_OLD("Oldest"),
    PRICE_HIGH("Price ↓"),
    PRICE_LOW("Price ↑"),
    COUNT_HIGH("Count ↓"),
    COUNT_LOW("Count ↑"),
    RARITY("Rarity"),
    MISSING_FIRST("Missing"),
    ;

    fun sort(entries: List<DropEntry>): List<DropEntry> {
        val rarityRank = mapOf(
            "SPECIAL" to 0,
            "DIVINE" to 1,
            "MYTHIC" to 2,
            "LEGENDARY" to 3,
            "EPIC" to 4,
            "RARE" to 5,
            "UNCOMMON" to 6,
            "COMMON" to 7,
            "UNKNOWN" to 8,
        )
        return when (this) {
            NAME -> entries.sortedBy { it.safeName.lowercase() }
            DATE_NEW -> entries.sortedByDescending { ProgressStore.get(it.safeId)?.at ?: 0L }
            DATE_OLD -> entries.sortedBy { ProgressStore.get(it.safeId)?.at ?: Long.MAX_VALUE }
            PRICE_HIGH -> entries.sortedByDescending { PriceStore.get(it.safeId) }
            PRICE_LOW -> entries.sortedBy { PriceStore.get(it.safeId) }
            COUNT_HIGH -> entries.sortedByDescending { ProgressStore.get(it.safeId)?.count ?: 0 }
            COUNT_LOW -> entries.sortedBy { ProgressStore.get(it.safeId)?.count ?: 0 }
            RARITY -> entries.sortedWith(
                compareBy<DropEntry> { rarityRank[it.safeRarity.uppercase()] ?: 9 }
                    .thenBy { it.safeName.lowercase() },
            )
            MISSING_FIRST -> entries.sortedWith(
                compareBy<DropEntry> { ProgressStore.isObtained(it.safeId) }
                    .thenBy { it.safeName.lowercase() },
            )
        }
    }
}
