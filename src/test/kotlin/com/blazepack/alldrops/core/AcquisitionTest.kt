package com.blazepack.alldrops.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SourceContextTest {
    @Test
    fun `dungeon floor from the scoreboard, normal and master mode`() {
        val f5 = SourceContext.fromScoreboard(listOf("§707/12/26 §8m12AB", " ", " §7⏣ §cThe Catacombs §7(F5)", "Keys: §c■ §c✖ §8§l| §6■ §a✔"))
        assertEquals(5, f5.dungeonFloor)
        assertFalse(f5.masterMode)
        val m3 = SourceContext.fromScoreboard(listOf("  The Catacombs (M3)"))
        assertEquals(3, m3.dungeonFloor)
        assertTrue(m3.masterMode)
        assertEquals(0, SourceContext.fromScoreboard(listOf(" ⏣ The Catacombs (E)")).dungeonFloor)
    }

    @Test
    fun `slayer quest and tier, including tier 5 boss names`() {
        val v = SourceContext.fromScoreboard(listOf(" ⏣ Void Sepulture", "", "Slayer Quest", "Voidgloom Seraph IV", "Slay the boss!"))
        assertEquals("Voidgloom Seraph", v.slayerBoss)
        assertEquals(4, v.slayerTier)
        assertEquals("Void Sepulture", v.area)
        val atoned = SourceContext.fromScoreboard(listOf("Slayer Quest", "§cAtoned Horror V", "(1,200/2,400) Combat XP"))
        assertEquals("Revenant Horror", atoned.slayerBoss)
        assertEquals(5, atoned.slayerTier)
        val rift = SourceContext.fromScoreboard(listOf(" ф Stillgore Château", "Slayer Quest", "Riftstalker Bloodfiend III"))
        assertEquals("Riftstalker Bloodfiend", rift.slayerBoss)
        assertEquals("Stillgore Château", rift.area)
    }

    @Test
    fun `no scoreboard means no context`() {
        val c = SourceContext.fromScoreboard(emptyList())
        assertNull(c.dungeonFloor)
        assertNull(c.slayerBoss)
        assertNull(c.area)
    }

    @Test
    fun `roman numerals`() {
        assertEquals(7, SourceContext.fromRoman("VII"))
        assertEquals(4, SourceContext.fromRoman("IV"))
        assertNull(SourceContext.fromRoman("Q"))
    }
}

class SourceResolverTest {
    private val inM5 = SourceContext(dungeonFloor = 5, masterMode = true)
    private val voidT4 = SourceContext(slayerBoss = "Voidgloom Seraph", slayerTier = 4, area = "Void Sepulture")

    @Test
    fun `dungeon drops get the floor and mode`() {
        val s = SourceResolver.resolve(inM5, "Shared Floor Loot", "dungeons")
        assertEquals("dungeon:M5", s.key)
        assertEquals("Master Mode Floor 5", s.label)
        assertEquals("Floor 3", SourceResolver.resolve(SourceContext(dungeonFloor = 3), null, "dungeons").label)
    }

    @Test
    fun `slayer loot gets boss and tier only when it belongs to that boss`() {
        assertEquals("Voidgloom Seraph IV", SourceResolver.resolve(voidT4, "Voidgloom Seraph", "slayers").label)
        assertEquals("slayer:voidgloom_seraph:4", SourceResolver.resolve(voidT4, "Shared Slayer Loot", "slayers").key)
        // A dye counts as slayer loot only if the catalog lists the boss as a source.
        assertEquals("Voidgloom Seraph IV", SourceResolver.resolve(voidT4, "Drop Dyes", "dyes", listOf("Voidgloom Seraph (RNG meter)")).label)
        assertEquals("Void Sepulture", SourceResolver.resolve(voidT4, "Drop Dyes", "dyes", listOf("Zealot (0.00006%)")).label)
        // Another boss's item during this quest is not attributed to this boss.
        assertEquals("Void Sepulture", SourceResolver.resolve(voidT4, "Revenant Horror", "slayers").label)
    }

    @Test
    fun `unknown when nothing is known, never a catalog guess`() {
        assertEquals(AcquisitionSource.UNKNOWN, SourceResolver.resolve(SourceContext(), "Revenant Horror", "slayers", listOf("Revenant Horror")))
    }
}

class AcquisitionBreakdownTest {
    private fun rec(key: String, label: String) = AcquisitionRecord("RECOMBOBULATOR_3000", key, label, 0)

    @Test
    fun `recombobulator example from the request`() {
        val records = List(4) { rec("dungeon:F5", "Floor 5") } + List(10) { rec("dungeon:M3", "Master Mode Floor 3") } +
            List(19) { rec("dungeon:M5", "Master Mode Floor 5") }
        val rows = AcquisitionBreakdown.of(records, total = 33)
        assertEquals(listOf("Master Mode Floor 5", "Master Mode Floor 3", "Floor 5"), rows.map { it.label })
        assertEquals(listOf(19, 10, 4), rows.map { it.count })
        assertEquals(57.6, rows[0].percent, 0.05)
        assertEquals(30.3, rows[1].percent, 0.05)
        assertEquals(12.1, rows[2].percent, 0.05)
    }

    @Test
    fun `drops without a record are shown separately`() {
        val rows = AcquisitionBreakdown.of(listOf(rec("dungeon:F5", "Floor 5")), total = 3)
        assertEquals(AcquisitionBreakdown.UNTRACKED_KEY, rows[0].key)
        assertEquals(2, rows[0].count)
        assertEquals(100.0, rows.sumOf { it.percent }, 0.001)
    }

    @Test
    fun `empty history gives no rows`() {
        assertTrue(AcquisitionBreakdown.of(emptyList(), 0).isEmpty())
    }
}

class DedupeWindowTest {
    @Test
    fun `same item from the same source within the window is a duplicate`() {
        val d = DedupeWindow(2_000)
        assertTrue(d.accept("RECOMB", "dungeon:M5", 1_000))
        assertFalse(d.accept("RECOMB", "dungeon:M5", 2_500))
        assertTrue(d.accept("RECOMB", "dungeon:M5", 5_000))
    }

    @Test
    fun `different items or sources are never merged`() {
        val d = DedupeWindow(2_000)
        assertTrue(d.accept("RECOMB", "dungeon:M5", 1_000))
        assertTrue(d.accept("RECOMB", "dungeon:F5", 1_100))
        assertTrue(d.accept("HANDLE", "dungeon:M5", 1_200))
    }
}
