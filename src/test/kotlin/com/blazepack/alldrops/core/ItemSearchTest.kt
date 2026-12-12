package com.blazepack.alldrops.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ItemSearchTest {
    private val docs = listOf(
        ItemSearch.Doc("RECOMB", "Recombobulator 3000", "RECOMBOBULATOR_3000", groups = listOf("Dungeons", "Shared Floor Loot")),
        ItemSearch.Doc("HANDLE", "Necron's Handle", "NECRON_HANDLE", groups = listOf("Dungeons", "Floor 7 · Necron", "f7 m7")),
        ItemSearch.Doc("NECRON_DYE", "Necron Dye", "DYE_NECRON", groups = listOf("Dyes", "Drop Dyes")),
        ItemSearch.Doc("JUDGE", "Judgement Core", "JUDGEMENT_CORE", groups = listOf("Slayers", "Voidgloom Seraph")),
        ItemSearch.Doc("CHIMERA", "Chimera 1 Book", "ULTIMATE_CHIMERA;1", aliases = listOf("Enchanted Book (Chimera I)"), groups = listOf("Diana")),
        ItemSearch.Doc("BYZ", "Byzantium Dye", "DYE_BYZANTIUM", groups = listOf("Dyes", "Drop Dyes")),
    )
    private val search = ItemSearch(docs)
    private fun top(q: String) = search.search(q).firstOrNull()?.value
    private fun all(q: String) = search.search(q).map { it.value }

    @Test
    fun `full and partial names, any case`() {
        assertEquals("RECOMB", top("Recombobulator 3000"))
        assertEquals("RECOMB", top("recomb"))
        assertEquals("JUDGE", top("JUDGEMENT"))
        assertEquals("JUDGE", top("core"))
    }

    @Test
    fun `exact and prefix matches rank above substring matches`() {
        assertEquals(listOf("NECRON_DYE", "HANDLE"), all("necron"))
    }

    @Test
    fun `searching a group finds everything in it`() {
        assertEquals(setOf("NECRON_DYE", "BYZ"), all("dye").toSet())
        assertEquals(listOf("HANDLE"), all("f7"))
        assertEquals(listOf("JUDGE"), all("voidgloom"))
    }

    @Test
    fun `aliases and ids are searchable`() {
        assertEquals("CHIMERA", top("enchanted book chimera"))
        assertEquals("RECOMB", top("RECOMBOBULATOR_3000"))
    }

    @Test
    fun `small misspellings still match`() {
        assertEquals("RECOMB", top("recombobulater"))
        assertEquals("JUDGE", top("judgment core"))
        assertEquals("BYZ", top("byzantum"))
        assertTrue("HANDLE" in all("necorn handle"))
    }

    @Test
    fun `nothing matches gibberish or blank`() {
        assertTrue(all("zzzzqqq").isEmpty())
        assertTrue(all("   ").isEmpty())
    }

    @Test
    fun `edit distance counts transpositions as one`() {
        assertEquals(1, ItemSearch.distance("necorn", "necron"))
        assertEquals(1, ItemSearch.distance("core", "core1"))
        assertEquals(0, ItemSearch.distance("same", "same"))
    }
}
