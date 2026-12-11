package com.blazepack.alldrops.core

import java.nio.file.Files
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SafeFilesTest {
    @Test
    fun `atomic write creates parents and replaces content`() {
        val dir = Files.createTempDirectory("alldrops")
        val file = dir.resolve("nested/progress.json")
        SafeFiles.writeAtomic(file, "one")
        SafeFiles.writeAtomic(file, "two")
        assertEquals("two", file.readText())
        assertEquals(false, Files.exists(file.resolveSibling("progress.json.tmp")))
    }

    @Test
    fun `read reports missing and ok`() {
        val dir = Files.createTempDirectory("alldrops")
        assertIs<SafeFiles.ReadResult.Missing>(SafeFiles.read(dir.resolve("nope.json")))
        val f = dir.resolve("a.json").also { it.writeText("{}") }
        assertEquals("{}", (SafeFiles.read(f) as SafeFiles.ReadResult.Ok).text)
    }

    @Test
    fun `corrupt backup copies the file aside`() {
        val dir = Files.createTempDirectory("alldrops")
        val f = dir.resolve("history.json").also { it.writeText("{broken") }
        val backup = assertNotNull(SafeFiles.backupCorrupt(f, now = 42))
        assertEquals("history.json.corrupt-42", backup.fileName.toString())
        assertEquals("{broken", backup.readText())
        assertNull(SafeFiles.backupCorrupt(dir.resolve("missing.json")))
    }
}
