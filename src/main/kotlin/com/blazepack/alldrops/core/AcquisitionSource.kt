package com.blazepack.alldrops.core

/**
 * Where a drop came from, as precisely as the game told us. [key] is stable and is what history
 * rows are grouped by ("dungeon:M5", "slayer:voidgloom_seraph:4"); [label] is what the GUI shows.
 */
data class AcquisitionSource(val kind: Kind, val key: String, val label: String) {
    enum class Kind { DUNGEON, SLAYER, AREA, MANUAL, UNKNOWN }

    companion object {
        val UNKNOWN = AcquisitionSource(Kind.UNKNOWN, "unknown", "Unknown source")
        val MANUAL = AcquisitionSource(Kind.MANUAL, "manual", "Marked by hand")

        fun dungeon(master: Boolean, floor: Int): AcquisitionSource =
            if (floor == 0) {
                AcquisitionSource(Kind.DUNGEON, "dungeon:E", "Entrance")
            } else {
                val code = (if (master) "M" else "F") + floor
                AcquisitionSource(Kind.DUNGEON, "dungeon:$code", (if (master) "Master Mode Floor " else "Floor ") + floor)
            }

        fun slayer(boss: String, tier: Int?): AcquisitionSource {
            val slug = boss.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
            return if (tier == null) {
                AcquisitionSource(Kind.SLAYER, "slayer:$slug", boss)
            } else {
                AcquisitionSource(Kind.SLAYER, "slayer:$slug:$tier", "$boss ${SourceContext.roman(tier)}")
            }
        }

        fun area(area: String): AcquisitionSource =
            AcquisitionSource(Kind.AREA, "area:" + area.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_'), area)
    }
}

/**
 * What the sidebar scoreboard said when a drop arrived. Built from plain (colour-stripped)
 * lines, so it is unit tested against real Hypixel scoreboard text.
 *
 * Formats (from Hypixel, cross-checked with SkyHanni's tested patterns):
 * - dungeon: " ⏣ The Catacombs (F7)" / "(M5)" / "(E)". Newer clients show a private-use icon
 *   instead of ⏣, so the symbol is not required.
 * - slayer: a "Slayer Quest" line followed by e.g. "Voidgloom Seraph IV" (T5 bosses have their
 *   own names, e.g. "Atoned Horror V").
 * - area: " ⏣ Village", " ф Wizard Tower" (Rift).
 */
data class SourceContext(
    val dungeonFloor: Int? = null,
    val masterMode: Boolean = false,
    val slayerBoss: String? = null,
    val slayerTier: Int? = null,
    val area: String? = null,
) {
    val inDungeon: Boolean get() = dungeonFloor != null

    companion object {
        private val FORMATTING = Regex("§.")
        private val DUNGEON = Regex("""The Catacombs \((?<code>E|[FM][1-7])\)""")
        private val AREA = Regex("""^\s*[⏣ф-]\s*(?<area>.+?)\s*$""")
        private val TIER = Regex("""^(?<boss>.+?)\s+(?<tier>[IVX]+|\d+)$""")

        /** Slayer boss names as the scoreboard prints them, mapped to the catalog's boss name. */
        val SLAYER_BOSSES: Map<String, String> = linkedMapOf(
            "Revenant Horror" to "Revenant Horror",
            "Atoned Horror" to "Revenant Horror",
            "Tarantula Broodfather" to "Tarantula Broodfather",
            "Conjoined Brood" to "Tarantula Broodfather",
            "Sven Packmaster" to "Sven Packmaster",
            "Packmaster Soul" to "Sven Packmaster",
            "Voidgloom Seraph" to "Voidgloom Seraph",
            "Inferno Demonlord" to "Inferno Demonlord",
            "Riftstalker Bloodfiend" to "Riftstalker Bloodfiend",
            "Bloodfiend" to "Riftstalker Bloodfiend",
        )

        fun fromScoreboard(rawLines: List<String>): SourceContext {
            val lines = rawLines.map { it.replace(FORMATTING, "").replace(' ', ' ').trim() }.filter { it.isNotEmpty() }
            var floor: Int? = null
            var master = false
            var area: String? = null
            for (line in lines) {
                DUNGEON.find(line)?.let { m ->
                    val code = m.groups["code"]!!.value
                    floor = if (code == "E") 0 else code.substring(1).toInt()
                    master = code.startsWith("M")
                }
                if (area == null) AREA.matchEntire(line)?.let { area = it.groups["area"]!!.value }
            }
            var boss: String? = null
            var tier: Int? = null
            val questAt = lines.indexOfFirst { it.equals("Slayer Quest", ignoreCase = true) }
            if (questAt >= 0) {
                lines.getOrNull(questAt + 1)?.let { quest ->
                    val m = TIER.matchEntire(quest)
                    val name = m?.groups?.get("boss")?.value ?: quest
                    val canonical = SLAYER_BOSSES.entries.firstOrNull { name.endsWith(it.key) }?.value
                    if (canonical != null) {
                        boss = canonical
                        tier = m?.groups?.get("tier")?.value?.let(::parseTier)
                    }
                }
            }
            return SourceContext(floor, master, boss, tier, if (floor != null) null else area)
        }

        fun parseTier(s: String): Int? = s.toIntOrNull() ?: fromRoman(s)

        fun fromRoman(s: String): Int? {
            val values = mapOf('I' to 1, 'V' to 5, 'X' to 10)
            var total = 0
            var prev = 0
            for (c in s.uppercase().reversed()) {
                val v = values[c] ?: return null
                total += if (v < prev) -v else v
                prev = maxOf(prev, v)
            }
            return total.takeIf { it > 0 }
        }

        fun roman(n: Int): String = when (n) {
            1 -> "I"; 2 -> "II"; 3 -> "III"; 4 -> "IV"; 5 -> "V"; 6 -> "VI"; 7 -> "VII"
            else -> n.toString()
        }
    }
}

/**
 * Decides a drop's source from what we know at the moment it arrived. Rules, most specific first:
 * 1. Dungeon reward chests and drops inside the Catacombs → the floor, Normal or Master Mode.
 * 2. Drops while a slayer quest is active, for items the catalog lists under that slayer boss
 *    (or shared slayer loot, or any item whose sources name that boss) → that boss and tier.
 * 3. Anything else with a known scoreboard area → the area.
 * 4. Otherwise [AcquisitionSource.UNKNOWN] — never a guess from the catalog.
 */
object SourceResolver {
    fun resolve(
        ctx: SourceContext,
        itemSubgroup: String?,
        itemCategory: String?,
        itemSources: List<String> = emptyList(),
    ): AcquisitionSource {
        val floor = ctx.dungeonFloor
        if (floor != null) return AcquisitionSource.dungeon(ctx.masterMode, floor)
        val boss = ctx.slayerBoss
        if (boss != null) {
            val slayerItem = itemCategory == "slayers" &&
                (itemSubgroup == null || itemSubgroup == boss || itemSubgroup.startsWith("Shared"))
            // Other items (e.g. dyes) count as slayer loot only if the catalog lists that boss as a source.
            val listedSource = itemSources.any { it.contains(boss, ignoreCase = true) }
            if (slayerItem || listedSource) return AcquisitionSource.slayer(boss, ctx.slayerTier)
        }
        ctx.area?.let { return AcquisitionSource.area(it) }
        return AcquisitionSource.UNKNOWN
    }
}
