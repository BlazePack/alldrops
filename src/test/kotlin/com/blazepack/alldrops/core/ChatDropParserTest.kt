package com.blazepack.alldrops.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ChatDropParserTest {
    private fun item(line: String) = ChatDropParser.parse(line)?.itemName

    @Test
    fun `magic find lines with and without parentheses`() {
        assertEquals("Scythe Blade", item("RARE DROP! Scythe Blade (+275% ✯ Magic Find)"))
        assertEquals("Shard of the Shredded", item("VERY RARE DROP!  (Shard of the Shredded) (+300% ✯ Magic Find)"))
        assertEquals("Judgement Core", item("§d§lCRAZY RARE DROP! §r§6Judgement Core"))
        assertEquals("Overflux Capacitor", item("PRAY TO RNGESUS DROP! (Overflux Capacitor)"))
    }

    @Test
    fun `nested parentheses keep the full item name`() {
        assertEquals("Enchanted Book (Chimera I)", item("RARE DROP! Enchanted Book (Chimera I) (+150% ✯ Magic Find)"))
        assertEquals("Enchanted Book (Chimera I)", item("RARE DROP! (Enchanted Book (Chimera I))"))
    }

    @Test
    fun `player chat is ignored`() {
        assertNull(ChatDropParser.parse("[MVP+] Someone: RARE DROP! Scythe Blade"))
    }

    @Test
    fun `dye lines carry the finder`() {
        val d = ChatDropParser.parse("WOW! [MVP++] Roi_99 found a Byzantium Dye #1,204!")!!
        assertEquals(DropSource.DYE, d.source)
        assertEquals("Byzantium Dye", d.itemName)
        assertEquals("Roi_99", d.player)
        assertEquals("Aquamarine Dye", item("WOW! Steve found an Aquamarine Dye!"))
    }

    @Test
    fun `crop and pet lines`() {
        assertEquals("Cropie", item("RARE CROP! Cropie (Armor Set Bonus)"))
        assertEquals("Fermento", item("CRAZY RARE CROP! Fermento"))
        val pet = ChatDropParser.parse("PET DROP! Baby Yeti (+300% ✯ Magic Find)")!!
        assertEquals(DropSource.PET, pet.source)
        assertEquals("Baby Yeti", pet.itemName)
    }

    @Test
    fun `unrelated lines return null`() {
        assertNull(ChatDropParser.parse(""))
        assertNull(ChatDropParser.parse("You picked up a Rotten Flesh"))
    }

    @Test
    fun `name keys normalise formatting, quantity and parentheses`() {
        assertEquals("scythe blade", DropNames.key("§6(Scythe  Blade)"))
        assertEquals("foul flesh", DropNames.key("2x Foul Flesh"))
        assertEquals("baby yeti", DropNames.key("[Lvl 1] Baby Yeti"))
        assertEquals(listOf("baby yeti", "baby yeti pet"), DropNames.candidates("Baby Yeti"))
        assertEquals(listOf("flying fish pet", "flying fish"), DropNames.candidates("Flying Fish Pet"))
        assertEquals(emptyList(), DropNames.candidates("  "))
    }

    @Test
    fun `dungeon reward chest lines name the player and chest`() {
        val p = ChatDropParser.parse("§6§lRARE REWARD! §r§bLeebys §r§efound a §r§6Recombobulator 3000 §r§ein their Obsidian Chest§r§e!")!!
        assertEquals(DropSource.DUNGEON_CHEST, p.source)
        assertEquals("Recombobulator 3000", p.itemName)
        assertEquals("Leebys", p.player)
        assertEquals("Obsidian", p.chest)
        assertEquals("Necron's Handle", ChatDropParser.parse("RARE REWARD! [MVP+] Some_Player found a Necron's Handle in their Bedrock Chest!")?.itemName)
    }
}

class PriceIdsTest {
    @Test
    fun `bazaar candidates map books to ENCHANTMENT ids`() {
        assertEquals(listOf("ENCHANTMENT_ULTIMATE_CHIMERA_1", "ULTIMATE_CHIMERA;1", "ULTIMATE_CHIMERA"), PriceIds.bazaarCandidates("ULTIMATE_CHIMERA;1", isBook = true))
        assertEquals(listOf("RECOMBOBULATOR_3000"), PriceIds.bazaarCandidates("RECOMBOBULATOR_3000", isBook = false))
    }

    @Test
    fun `coflnet sales query handles pets and refuses other levelled ids`() {
        assertEquals("PET_BABY_YETI?Rarity=LEGENDARY", PriceIds.coflnetSalesQuery("BABY_YETI;4", isPet = true))
        assertEquals("JUDGEMENT_CORE", PriceIds.coflnetSalesQuery("JUDGEMENT_CORE", isPet = false))
        assertNull(PriceIds.coflnetSalesQuery("ZOMBIE_SLAYER_RUNE;1", isPet = false))
        assertNull(PriceIds.coflnetSalesQuery("ODD;9", isPet = true))
    }
}
