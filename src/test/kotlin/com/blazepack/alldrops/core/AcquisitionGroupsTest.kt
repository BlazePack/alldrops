package com.blazepack.alldrops.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AcquisitionGroupsTest {
    private val hour = 3_600_000L
    private fun rec(key: String, label: String, at: Long) = AcquisitionEntry(key, label, at)

    @Test
    fun zeroRecords() {
        val v = AcquisitionGroups.build(emptyList(), AcquisitionGroups.Mode.SOURCE, 10, collectionCount = 0)
        assertTrue(v.records.isEmpty())
        assertFalse(v.grouped)
        assertEquals(0, v.unrecorded)
    }

    @Test
    fun oneRecordAndManualCount() {
        val v = AcquisitionGroups.build(listOf(rec("dungeon:M5", "Master Mode Floor 5", 5)), AcquisitionGroups.Mode.SOURCE, 10, collectionCount = 3)
        assertFalse(v.grouped)
        assertEquals(1, v.records.size)
        assertEquals(2, v.unrecorded)
    }

    @Test
    fun fewRecordsStayIndividualNewestFirst() {
        val rows = listOf(rec("dungeon:F5", "Floor 5", 1), rec("dungeon:M3", "Master Mode Floor 3", 3), rec("dungeon:M5", "Master Mode Floor 5", 2))
        val v = AcquisitionGroups.build(rows, AcquisitionGroups.Mode.SOURCE, 10, 3)
        assertFalse(v.grouped)
        assertEquals(listOf(3L, 2L, 1L), v.records.map { it.at })
    }

    @Test
    fun recombobulatorExampleGroupsBySourceWithExactTotals() {
        val rows = (1..4).map { rec("dungeon:F5", "Floor 5", it.toLong()) } +
            (1..10).map { rec("dungeon:M3", "Master Mode Floor 3", 100L + it) } +
            (1..19).map { rec("dungeon:M5", "Master Mode Floor 5", 200L + it) }
        val v = AcquisitionGroups.build(rows, AcquisitionGroups.Mode.SOURCE, 10, 33)
        assertTrue(v.grouped)
        assertEquals(listOf("Master Mode Floor 5" to 19, "Master Mode Floor 3" to 10, "Floor 5" to 4), v.groups.map { it.label to it.count })
        assertEquals(33, v.groups.sumOf { it.count })
        assertEquals(33, v.records.size)
        // Records inside a group keep their timestamps, newest first.
        assertEquals(219L, v.groups[0].records.first().at)
    }

    @Test
    fun hundredsOfRecordsMixedAndUnknownSources() {
        val rows = (1..700).map { rec(if (it % 7 == 0) "" else "slayer:voidgloom_seraph:${it % 3 + 2}", "Voidgloom Seraph", it.toLong()) }
        val v = AcquisitionGroups.build(rows, AcquisitionGroups.Mode.SOURCE, 10, 700)
        assertEquals(700, v.groups.sumOf { it.count })
        val unknown = v.groups.single { it.key == AcquisitionGroups.UNKNOWN_KEY }
        assertEquals(AcquisitionGroups.UNKNOWN_LABEL, unknown.label)
        assertEquals(100, unknown.count)
    }

    @Test
    fun exactDuplicatesRemoved() {
        val rows = listOf(rec("dungeon:M5", "M5", 10), rec("dungeon:M5", "M5", 10), rec("dungeon:M5", "M5", 11))
        val v = AcquisitionGroups.build(rows, AcquisitionGroups.Mode.SOURCE, 10, 3)
        assertEquals(2, v.records.size)
        assertEquals(1, v.unrecorded)
    }

    @Test
    fun dianaGroupsBySessionAndDay() {
        val day = 24 * hour
        val rows = (0 until 8).map { rec("area:hub", "Hub", day * 10 + it * 10 * 60_000L) } + // one evening
            (0 until 12).map { rec("area:hub", "Hub", day * 13 + it * 5 * 60_000L) } +
            (0 until 5).map { rec("area:hub", "Hub", day * 13 + 8 * hour + it * 60_000L) } // same day, later session
        val v = AcquisitionGroups.build(rows, AcquisitionGroups.Mode.SESSION, 10, 25, sessionPrefix = "Diana event", dayLabel = { "D${it / day}" })
        assertEquals(listOf("Diana event · D13 (#2)" to 5, "Diana event · D13 (#1)" to 12, "Diana event · D10" to 8), v.groups.map { it.label to it.count })
        assertEquals(25, v.groups.sumOf { it.count })
    }

    @Test
    fun modeIsDataDriven() {
        assertEquals(AcquisitionGroups.Mode.SESSION, AcquisitionGroups.modeFor("diana"))
        assertEquals(AcquisitionGroups.Mode.SOURCE, AcquisitionGroups.modeFor("dungeons"))
    }
}
