package com.blazepack.alldrops.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SkyBlockCalendarTest {
    @Test
    fun `year 531 is the current year in December 2026`() {
        // 2026-12-11T09:05Z, the time of the election API answer used while building this.
        assertEquals(531, SkyBlockCalendar.at(1_796_979_918_391L).year)
    }

    @Test
    fun `month and day boundaries`() {
        val start = SkyBlockCalendar.start(SkyBlockDate(531, 8, 29))
        assertEquals(SkyBlockDate(531, 8, 29), SkyBlockCalendar.at(start))
        assertEquals(SkyBlockDate(531, 8, 28), SkyBlockCalendar.at(start - 1))
        assertEquals("Autumn", SkyBlockCalendar.at(start).monthName)
    }

    @Test
    fun `next window is the current one when inside it`() {
        val inside = SkyBlockCalendar.start(SkyBlockDate(531, 3, 2))
        val w = SkyBlockCalendar.nextWindow(inside, null, 1, 3)
        assertTrue(inside in w)
        val after = SkyBlockCalendar.start(SkyBlockDate(531, 3, 5))
        val next = SkyBlockCalendar.nextWindow(after, null, 1, 3)
        assertEquals(SkyBlockDate(531, 4, 1), SkyBlockCalendar.at(next.first))
    }
}

class DropModifiersTest {
    private val year531 = SkyBlockCalendar.start(SkyBlockDate(531, 5, 10))
    private val file = ModifierFile(
        vincent = mapOf("531" to VincentYear(x2 = listOf("DYE_MANGO", "DYE_MYTHOLOGICAL"), x3 = listOf("DYE_CYCLAMEN"))),
        modifiers = listOf(
            ModifierDef(id = "vincent", title = "Vincent", activation = ModifierActivation(type = "vincent")),
            ModifierDef(id = "mf", title = "Magic Find", appliesTo = ModifierTarget(detects = listOf("magic_find"), excludeSubgroups = listOf("Pests")), activation = ModifierActivation(type = "always")),
            ModifierDef(id = "ritual", title = "Ritual", gatesAvailability = true, appliesTo = ModifierTarget(categories = listOf("diana")), activation = ModifierActivation(type = "perk", perks = listOf("Mythological Ritual"))),
            ModifierDef(
                id = "festival", title = "Fishing Festival", gatesAvailability = true,
                appliesTo = ModifierTarget(sourceContains = listOf("Shark")),
                activation = ModifierActivation(type = "calendar", perks = listOf("Fishing Festival"), notMayor = "Foxy", fromDay = 1, toDay = 3),
            ),
            ModifierDef(id = "rng", title = "RNG", appliesTo = ModifierTarget(rngMeter = true), activation = ModifierActivation(type = "always")),
            ModifierDef(id = "jerry", title = "Workshop", appliesTo = ModifierTarget(ids = listOf("BABY_YETI;4")), activation = ModifierActivation(type = "calendar", month = 12, fromDay = 1, toDay = 31, realMonth = 12)),
        ),
    )
    private val marinaDiana = LiveState(year531, setOf("Fishing Festival", "Double Trouble", "Mythological Ritual"), "Marina", "Diana")

    private fun apply(item: ModifierItem, live: LiveState) = DropModifiers.forItem(file, item, live).associateBy { it.def.id }

    @Test
    fun `vincent multipliers come from the current year only`() {
        val cyclamen = apply(ModifierItem("DYE_CYCLAMEN", "dyes", "Drop Dyes", emptyList()), marinaDiana)["vincent"]!!
        assertEquals(ModifierStatus.ACTIVE, cyclamen.status)
        assertEquals(3.0, cyclamen.multiplier)
        assertEquals(2.0, apply(ModifierItem("DYE_MANGO", "dyes", "Drop Dyes", emptyList()), marinaDiana)["vincent"]!!.multiplier)
        assertTrue("vincent" !in apply(ModifierItem("DYE_BYZANTIUM", "dyes", "Drop Dyes", emptyList()), marinaDiana))
        // A year with no bundled data is "unknown", never last year's picks.
        val nextYear = marinaDiana.copy(now = SkyBlockCalendar.start(SkyBlockDate(532, 1, 1)))
        assertEquals(ModifierStatus.UNKNOWN, apply(ModifierItem("DYE_CYCLAMEN", "dyes", "Drop Dyes", emptyList()), nextYear)["vincent"]!!.status)
    }

    @Test
    fun `perk gates follow the live election data`() {
        val diana = ModifierItem("MINOS_RELIC", "diana", "Mythological Creatures", emptyList())
        assertEquals(ModifierStatus.ACTIVE, apply(diana, marinaDiana)["ritual"]!!.status)
        assertEquals(ModifierStatus.INACTIVE, apply(diana, LiveState(year531, setOf("Pathfinder"), "Aatrox"))["ritual"]!!.status)
        assertEquals(ModifierStatus.UNKNOWN, apply(diana, LiveState(year531))["ritual"]!!.status)
        assertEquals(ModifierStatus.UNKNOWN, apply(diana, LiveState(year531, setOf("Perkpocalypse"), "Jerry"))["ritual"]!!.status)
    }

    @Test
    fun `fishing festival needs the perk and the first three days`() {
        val shark = ModifierItem("MEGALODON;4", "fishing", "Event Sea Creatures", listOf("Great White Shark (1%)"))
        val day2 = marinaDiana.copy(now = SkyBlockCalendar.start(SkyBlockDate(531, 5, 2)))
        assertEquals(ModifierStatus.ACTIVE, apply(shark, day2)["festival"]!!.status)
        assertEquals(ModifierStatus.INACTIVE, apply(shark, marinaDiana)["festival"]!!.status) // day 10
        assertTrue(apply(shark, marinaDiana)["festival"]!!.detail.startsWith("Next: Late Summer 1"))
        val foxy = day2.copy(mayor = "Foxy")
        assertEquals(ModifierStatus.INACTIVE, apply(shark, foxy)["festival"]!!.status)
    }

    @Test
    fun `targets by chat format, rng meter and exclusions`() {
        val scythe = ModifierItem("SCYTHE_BLADE", "slayers", "Revenant Horror", emptyList(), detect = "magic_find", onRngMeter = true)
        val a = apply(scythe, marinaDiana)
        assertEquals(ModifierStatus.ALWAYS, a["mf"]!!.status)
        assertTrue("rng" in a)
        val pest = ModifierItem("CHIRPING_STEREO", "farming", "Pests", emptyList(), detect = "magic_find")
        assertTrue("mf" !in apply(pest, marinaDiana))
    }

    @Test
    fun `real-world december opens jerry's workshop`() {
        val yeti = ModifierItem("BABY_YETI;4", "fishing", "Event Sea Creatures", emptyList())
        // 2026-12-11 is in real December, SkyBlock Late Summer-ish: active because of the real month.
        assertEquals(ModifierStatus.ACTIVE, apply(yeti, LiveState(1_796_979_918_391L))["jerry"]!!.status)
    }

    @Test
    fun `modified odds and badge rules`() {
        assertEquals(41_666.67, DropModifiers.modifiedOneIn(125_000.0, 3.0), 0.01)
        assertEquals(1.0, DropModifiers.modifiedOneIn(2.0, 3.0))
        val boosted = DropModifiers.forItem(file, ModifierItem("DYE_CYCLAMEN", "dyes", "Drop Dyes", emptyList()), marinaDiana)
        assertTrue(DropModifiers.boostedNow(boosted))
    }
}

class PartialSourceTest {
    @Test
    fun `a modifier covering only some sources never gates the item`() {
        val file = ModifierFile(
            modifiers = listOf(
                ModifierDef(
                    id = "festival", gatesAvailability = true, appliesTo = ModifierTarget(sourceContains = listOf("Shark")),
                    activation = ModifierActivation(type = "always"),
                ),
            ),
        )
        val live = LiveState(0)
        val megalodon = DropModifiers.forItem(file, ModifierItem("MEGALODON;4", "fishing", "Event", listOf("Great White Shark (1%)")), live).single()
        assertTrue(megalodon.gates)
        val dye = DropModifiers.forItem(file, ModifierItem("DYE_AQUAMARINE", "dyes", "Drop Dyes", listOf("Squid (0.001%)", "Great White Shark (0.004%)")), live).single()
        assertEquals(listOf("Great White Shark (0.004%)"), dye.partialSources)
        assertTrue(!dye.gates)
    }
}

class ModifierMergeTest {
    private val file = ModifierFile(
        version = 1,
        vincent = mapOf("531" to VincentYear(x2 = listOf("DYE_MANGO"), x3 = listOf("DYE_CYCLAMEN"))),
        modifiers = listOf(ModifierDef(id = "vincent", title = "Vincent", activation = ModifierActivation(type = "vincent"))),
    )

    @Test
    fun `merge keeps bundled years and adds downloaded ones`() {
        val bundled = file.copy(version = 2)
        val remote = ModifierFile(version = 2, modifiers = file.modifiers, vincent = mapOf(
            "531" to VincentYear(x2 = listOf("DYE_A"), x3 = listOf("DYE_B")),
            "532" to VincentYear(x2 = listOf("DYE_C"), x3 = listOf("DYE_D")),
        ))
        val m = DropModifiers.merge(bundled, remote)
        assertEquals(listOf("DYE_A"), m.vincent!!["531"]!!.x2)
        assertEquals(listOf("DYE_D"), m.vincent!!["532"]!!.x3)
    }

    @Test
    fun `merge ignores an older or empty download's modifier list`() {
        val bundled = file.copy(version = 3)
        val older = ModifierFile(version = 2, modifiers = emptyList(), vincent = mapOf("532" to VincentYear(x3 = listOf("DYE_D"))))
        val m = DropModifiers.merge(bundled, older)
        assertEquals(bundled.modifiers, m.modifiers)
        assertEquals(listOf("DYE_D"), m.vincent!!["532"]!!.x3)
        assertEquals(bundled, DropModifiers.merge(bundled, null))
    }
}
