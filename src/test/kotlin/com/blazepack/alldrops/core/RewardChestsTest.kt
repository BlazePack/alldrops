package com.blazepack.alldrops.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RewardChestsTest {
    @Test
    fun `own chest claim line has no player name`() {
        val p = ChatDropParser.parse("   §6§lRARE REWARD! §r§6Recombobulator 3000")!!
        assertEquals(DropSource.DUNGEON_CHEST, p.source)
        assertEquals("Recombobulator 3000", p.itemName)
        assertNull(p.player)
        assertEquals("Enchanted Book (Giant Killer VII)", ChatDropParser.parse("    RARE REWARD! Enchanted Book (Giant Killer VII)")?.itemName)
        // Someone else's broadcast still names them, so it is filtered by player.
        assertEquals("Leebys", ChatDropParser.parse("RARE REWARD! Leebys found a Recombobulator 3000 in their Obsidian Chest!")?.player)
    }

    @Test
    fun `chest titles in the dungeon and in croesus`() {
        assertEquals("Obsidian", RewardChests.chestTier("Obsidian Chest"))
        assertEquals("Bedrock", RewardChests.chestTier("§8Bedrock"))
        assertNull(RewardChests.chestTier("Large Chest"))
        assertNull(RewardChests.chestTier("Croesus"))
        assertTrue(RewardChests.isCroesus("(1/3) Croesus"))
        assertTrue(RewardChests.isOpenButton("§aOpen Reward Chest"))
    }

    @Test
    fun `croesus run items give the floor and mode`() {
        val m6 = RewardChests.croesusRun("§cMaster Mode The Catacombs", listOf("§7Floor VI", "", "§7Chests expire in 2d"))!!
        assertEquals(6, m6.dungeonFloor)
        assertTrue(m6.masterMode)
        val f3 = RewardChests.croesusRun("The Catacombs", listOf("Floor III"))!!
        assertFalse(f3.masterMode)
        assertNull(RewardChests.croesusRun("Kuudra's Hollow", listOf("Infernal Tier")))
    }

    @Test
    fun `enchanted books are looked up by their enchantment`() {
        assertEquals("Enchanted Book (Giant Killer VII)", RewardChests.lookupName("Enchanted Book", listOf("§9Giant Killer VII", "§7Increases damage…")))
        assertEquals("Recombobulator 3000", RewardChests.lookupName("§6Recombobulator 3000", emptyList()))
        assertEquals("Wither Essence", RewardChests.lookupName("Wither Essence x24", emptyList()))
        assertNull(RewardChests.lookupName(" ", emptyList()))
    }

    @Test
    fun `a claim is recorded only once proven`() {
        val src = AcquisitionSource.dungeon(true, 6)
        val claim = PendingClaim(src, mapOf("RECOMBOBULATOR_3000" to 1, "GIANTS_SWORD" to 0), startedAt = 0)
        assertTrue(claim.confirm("RECOMBOBULATOR_3000")) // RARE REWARD chat line
        assertFalse(claim.confirm("RECOMBOBULATOR_3000")) // never twice
        assertEquals(emptyList(), claim.confirmFromInventory(mapOf("GIANTS_SWORD" to 0)))
        assertEquals(listOf("GIANTS_SWORD"), claim.confirmFromInventory(mapOf("GIANTS_SWORD" to 1)))
        assertTrue(claim.done)
        assertTrue(PendingClaim(src, mapOf("X" to 0), startedAt = 0).expired(7_000))
        assertTrue(PendingClaim.isStashMessage("One or more items didn't fit in your inventory and were added to your item stash!"))
    }

    @Test
    fun `profile messages`() {
        assertEquals("691d6a3b-23ea-4541-80b5-771facc73b16", ProfileChat.profileId("§8Profile ID: 691d6a3b-23ea-4541-80b5-771facc73b16"))
        assertEquals("Apple", ProfileChat.profileName("§aYou are playing on profile: §eApple §b(Co-op)"))
        assertNull(ProfileChat.profileId("Profile ID: nope"))
    }
}
