package com.blazepack.alldrops.core

/** Which chat line format produced a drop. Values match the catalog's `detect` field. */
enum class DropSource(val key: String) {
    MAGIC_FIND("magic_find"),
    DYE("dye_wow"),
    RARE_CROP("rare_crop"),
    PET("pet_drop"),
    DUNGEON_CHEST("dungeon_chest"),
}

/** A rare-drop chat line, parsed but not yet resolved against the catalog. */
data class ParsedDrop(
    val source: DropSource,
    val itemName: String,
    /** Set for broadcast lines (dyes) that name the finder; the caller checks it is the local player. */
    val player: String? = null,
    /** Dungeon reward chest tier ("Obsidian", "Bedrock", …) for [DropSource.DUNGEON_CHEST]. */
    val chest: String? = null,
)

/**
 * Pure chat-line parsing for rare drops. No Minecraft types, so it is unit tested.
 * Patterns follow Hypixel's formats (inspired by Skyblocker / SkyHanni, reimplemented).
 */
object ChatDropParser {
    private val FORMATTING = Regex("§.")
    private val MAGIC_FIND_SUFFIX = """(?:\s+\(\+[\d,.]+%?\s*[^)]*Magic Find\))?"""

    // RARE / VERY RARE / CRAZY RARE / INSANE / PRAY TO RNGESUS DROP! — the item may be wrapped in parentheses.
    private val MAGIC_FIND = Regex(
        """^(?!.*:)(?:RARE|VERY RARE|CRAZY RARE|INSANE|PRAY TO RNGESUS|PRAY RNGESUS) DROP!\s+""" +
            """(?:\((?<wrapped>.+?)\)|(?<item>.+?))$MAGIC_FIND_SUFFIX$""",
    )

    // WOW! [RANK] Player found a/an X Dye #1,234!
    private val DYE_WOW = Regex(
        """^WOW! (?:\[[A-Z+]+] )?(?<player>[A-Za-z0-9_]+) found (?:a |an )?(?<dye>[A-Za-z' -]+? Dye)(?: #[\d,]+)?!$""",
    )

    // RARE CROP! / VERY RARE CROP! / CRAZY RARE CROP! <crop> (...)
    private val RARE_CROP = Regex("""^(?:VERY |CRAZY )?RARE CROP! (?<crop>.+?)(?: \(.*)?$""")

    // PET DROP! <pet> (+300% ✯ Magic Find)
    private val PET_DROP = Regex("""^PET DROP! (?<pet>.+?)$MAGIC_FIND_SUFFIX$""")

    // RARE REWARD! [RANK] Player found a Recombobulator 3000 in their Obsidian Chest!
    private val DUNGEON_CHEST = Regex(
        """^RARE REWARD! (?:\[[A-Z+]+] )?(?<player>[A-Za-z0-9_]+) found (?:a |an )?(?<item>.+?) in their (?<chest>[A-Za-z]+) Chest!$""",
    )

    // Your own chest claim: "   RARE REWARD! Recombobulator 3000" (indented, no player name).
    // Format confirmed by Skyblocker's DungeonsSpecialEffects pattern.
    private val OWN_CHEST_REWARD = Regex("""^RARE REWARD! (?<item>[^:]+?)$""")

    fun stripFormatting(s: String): String = s.replace(FORMATTING, "")

    fun parse(raw: String): ParsedDrop? {
        val text = stripFormatting(raw).trim()
        if (text.isEmpty()) return null

        MAGIC_FIND.matchEntire(text)?.let { m ->
            val name = (m.groups["wrapped"] ?: m.groups["item"])?.value?.trim().orEmpty()
            return name.takeIf { it.isNotEmpty() }?.let { ParsedDrop(DropSource.MAGIC_FIND, it) }
        }
        DYE_WOW.matchEntire(text)?.let { m ->
            return ParsedDrop(DropSource.DYE, m.groups["dye"]!!.value.trim(), m.groups["player"]!!.value)
        }
        RARE_CROP.matchEntire(text)?.let { m ->
            return ParsedDrop(DropSource.RARE_CROP, m.groups["crop"]!!.value.trim())
        }
        DUNGEON_CHEST.matchEntire(text)?.let { m ->
            return ParsedDrop(DropSource.DUNGEON_CHEST, m.groups["item"]!!.value.trim(), m.groups["player"]!!.value, m.groups["chest"]!!.value)
        }
        OWN_CHEST_REWARD.matchEntire(text)?.let { m ->
            return ParsedDrop(DropSource.DUNGEON_CHEST, m.groups["item"]!!.value.trim())
        }
        PET_DROP.matchEntire(text)?.let { m ->
            return ParsedDrop(DropSource.PET, m.groups["pet"]!!.value.trim())
        }
        return null
    }
}

/**
 * Normalises display names so chat text and catalog names meet in one key space.
 * Both the catalog index and lookups go through [key], and lookups try every [candidates] entry.
 */
object DropNames {
    private val WRAPPING_PARENS = Regex("""^\((.*)\)$""")
    private val LEADING_QUANTITY = Regex("""^\d+x\s+""", RegexOption.IGNORE_CASE)
    private val TRAILING_QUANTITY = Regex("""\s+x\d+$""", RegexOption.IGNORE_CASE)
    private val PET_LEVEL = Regex("""^\[Lvl \d+]\s+""", RegexOption.IGNORE_CASE)
    private val WHITESPACE = Regex("""\s+""")

    fun key(name: String): String {
        var s = ChatDropParser.stripFormatting(name).trim()
        WRAPPING_PARENS.matchEntire(s)?.let { s = it.groupValues[1].trim() }
        s = s.replace(LEADING_QUANTITY, "").replace(TRAILING_QUANTITY, "").replace(PET_LEVEL, "")
        return s.replace(WHITESPACE, " ").trim().lowercase()
    }

    /** Lookup keys to try in order: the name itself, then with/without a trailing "Pet". */
    fun candidates(name: String): List<String> {
        val base = key(name)
        if (base.isEmpty()) return emptyList()
        val alt = if (base.endsWith(" pet")) base.removeSuffix(" pet").trim() else "$base pet"
        return listOf(base, alt).distinct()
    }
}
