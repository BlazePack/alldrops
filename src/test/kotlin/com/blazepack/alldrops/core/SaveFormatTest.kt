package com.blazepack.alldrops.core

import java.nio.file.Files
import java.time.LocalDate
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SaveFormatTest {
    @Test
    fun `version check`() {
        assertEquals(SaveFormat.Check.CURRENT, SaveFormat.check(null, 1))
        assertEquals(SaveFormat.Check.CURRENT, SaveFormat.check(1, 1))
        assertEquals(SaveFormat.Check.NEWER, SaveFormat.check(2, 1))
        assertEquals(SaveFormat.Check.OLDER, SaveFormat.check(1, 2))
    }

    @Test
    fun `daily backup once per day and keeps newest`() {
        val dir = Files.createTempDirectory("alldrops")
        val p = dir.resolve("progress.json").also { it.writeText("A") }
        val h = dir.resolve("history.json") // missing: skipped
        val root = dir.resolve("backups")
        val d1 = SaveFormat.dailyBackup(root, listOf(p, h), LocalDate.of(2026, 12, 1), keep = 2)
        assertEquals("A", d1!!.resolve("progress.json").readText())
        p.writeText("B")
        assertNull(SaveFormat.dailyBackup(root, listOf(p), LocalDate.of(2026, 12, 1), keep = 2))
        assertEquals("A", d1.resolve("progress.json").readText())
        SaveFormat.dailyBackup(root, listOf(p), LocalDate.of(2026, 12, 2), keep = 2)
        SaveFormat.dailyBackup(root, listOf(p), LocalDate.of(2026, 12, 3), keep = 2)
        val days = Files.list(root).use { s -> s.map { it.fileName.toString() }.toList() }.sorted()
        assertEquals(listOf("2026-12-02", "2026-12-03"), days)
    }

    @Test
    fun `newer file backed up once`() {
        val dir = Files.createTempDirectory("alldrops")
        val p = dir.resolve("progress.json").also { it.writeText("new") }
        val b = SaveFormat.backupNewer(p, 3)!!
        p.writeText("other")
        SaveFormat.backupNewer(p, 3)
        assertEquals("new", b.readText())
        assertTrue(b.fileName.toString().endsWith(".v3-backup"))
    }
}
