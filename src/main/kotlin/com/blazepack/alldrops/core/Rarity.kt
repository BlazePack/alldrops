package com.blazepack.alldrops.core

/**
 * SkyBlock item rarity tiers in ascending order. [UNKNOWN] covers missing or
 * unrecognised values from catalog JSON or saved history, and always ranks lowest.
 */
enum class Rarity(val label: String) {
    UNKNOWN("Unknown"),
    COMMON("Common"),
    UNCOMMON("Uncommon"),
    RARE("Rare"),
    EPIC("Epic"),
    LEGENDARY("Legendary"),
    MYTHIC("Mythic"),
    DIVINE("Divine"),
    SPECIAL("Special"),
    VERY_SPECIAL("Very Special"),
    ;

    companion object {
        private val byKey = entries.associateBy { it.name }

        /** Lenient parse: case-insensitive, spaces or dashes allowed ("very special"). Never throws. */
        fun parse(raw: String?): Rarity {
            if (raw.isNullOrBlank()) return UNKNOWN
            val key = raw.trim().uppercase().replace(' ', '_').replace('-', '_')
            return byKey[key] ?: UNKNOWN
        }
    }
}
