package com.blazepack.alldrops.core

/**
 * Dungeon reward chest screens and Croesus, as plain text so it is unit tested.
 *
 * - In the dungeon the chest screen is titled "<Tier> Chest"; in Croesus just "<Tier>"
 *   (titles cross-checked with Skyblocker's ChestValue).
 * - Slot 31 is the "Open Reward Chest" button; rewards are the other named items.
 * - Croesus lists one item per unclaimed run, named "The Catacombs" or
 *   "Master Mode The Catacombs", with a lore line "Floor V" (SkyHanni's CroesusChestTracker).
 */
object RewardChests {
    val TIERS = listOf("Wood", "Gold", "Diamond", "Emerald", "Obsidian", "Bedrock")
    const val OPEN_BUTTON_SLOT = 31
    private val FORMATTING = Regex("§.")
    private val FLOOR = Regex("""Floor (?<floor>[IVX]+)""")
    private val CROESUS = Regex("""^(?:\(\d+/\d+\) )?Croesus$""")

    private fun clean(s: String) = s.replace(FORMATTING, "").trim()

    /** "Obsidian" for "Obsidian Chest" / "Obsidian"; null for any other screen. */
    fun chestTier(title: String): String? {
        val t = clean(title).removeSuffix(" Chest").trim()
        return TIERS.firstOrNull { it == t }
    }

    fun isCroesus(title: String): Boolean = CROESUS.matches(clean(title))

    fun isOpenButton(name: String): Boolean = clean(name) == "Open Reward Chest"

    /** Floor of a Croesus run item, or null if [name]/[lore] isn't one. Entrance runs say "Entrance". */
    fun croesusRun(name: String, lore: List<String>): SourceContext? {
        val n = clean(name)
        if (!n.endsWith("The Catacombs")) return null
        val master = n.startsWith("Master Mode")
        val lines = lore.map(::clean)
        if (lines.any { it == "Entrance" || it.startsWith("Entrance") }) return SourceContext(dungeonFloor = 0)
        val floor = lines.firstNotNullOfOrNull { FLOOR.find(it)?.groups?.get("floor")?.value?.let(SourceContext::fromRoman) } ?: return null
        return SourceContext(dungeonFloor = floor, masterMode = master)
    }

    /**
     * The chat-style name used to look an item up in the catalog. Enchanted books show only
     * "Enchanted Book" as their name, with the enchantment on the first lore line.
     */
    fun lookupName(name: String, lore: List<String>): String? {
        val n = clean(name).replace(Regex("""\s+x\d+$"""), "")
        if (n.isEmpty()) return null
        if (n == "Enchanted Book") {
            val first = lore.map(::clean).firstOrNull { it.isNotEmpty() } ?: return null
            return "Enchanted Book ($first)"
        }
        return n
    }
}

/**
 * One click on "Open Reward Chest", waiting for proof that the items were really claimed:
 * the item showing up in the inventory, a matching "RARE REWARD!" chat line, or the
 * "added to your item stash" message (full inventory). A click that isn't confirmed within
 * [timeoutMs] (not enough coins, no key, already opened) records nothing.
 */
class PendingClaim(
    val source: AcquisitionSource,
    /** Catalog ids in the chest, with how many of each the inventory held at click time. */
    private val baseline: Map<String, Int>,
    val startedAt: Long,
    private val timeoutMs: Long = 6_000,
) {
    private val waiting = baseline.keys.toMutableSet()

    val done: Boolean get() = waiting.isEmpty()

    fun expired(now: Long) = now - startedAt > timeoutMs

    fun contains(id: String) = id in waiting

    /** A RARE REWARD line (or similar) named this item: it is claimed. */
    fun confirm(id: String): Boolean = waiting.remove(id)

    /** Items whose inventory count went up since the click. */
    fun confirmFromInventory(counts: Map<String, Int>): List<String> {
        val got = waiting.filter { (counts[it] ?: 0) > (baseline[it] ?: 0) }
        waiting.removeAll(got.toSet())
        return got
    }

    /** The stash message means the claim went through but nothing reached the inventory. */
    fun confirmAll(): List<String> {
        val all = waiting.toList()
        waiting.clear()
        return all
    }

    companion object {
        private val STASH = Regex("""(item stash|stashed away)""", RegexOption.IGNORE_CASE)
        fun isStashMessage(line: String) = STASH.containsMatchIn(line)
    }
}

/** SkyBlock profile messages sent when you join SkyBlock or switch profiles. */
object ProfileChat {
    private val ID = Regex("""^Profile ID: (?<id>[0-9a-fA-F-]{32,36})""")
    private val NAME = Regex("""^You are playing on profile: (?<name>[A-Za-z]+)""")

    fun profileId(line: String): String? = ID.find(ChatDropParser.stripFormatting(line).trim())?.groups?.get("id")?.value?.lowercase()

    fun profileName(line: String): String? = NAME.find(ChatDropParser.stripFormatting(line).trim())?.groups?.get("name")?.value
}
