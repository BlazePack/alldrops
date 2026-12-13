package com.blazepack.alldrops.core

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.LocalDate
import java.time.ZoneId

/**
 * Save file versions and daily backups.
 *
 * Every save file carries a `version`. Files from before versions existed have none and are
 * read as version 1 (same layout). A file written by a NEWER AllDrops than this one may hold
 * fields this version would drop on its next save, so it is copied aside first.
 */
object SaveFormat {
    /** Current layout of progress.json, history.json and settings.json. */
    const val CURRENT = 1

    enum class Check { CURRENT, OLDER, NEWER }

    fun check(found: Int?, current: Int = CURRENT): Check {
        val v = found ?: 1
        return when {
            v > current -> Check.NEWER
            v < current -> Check.OLDER
            else -> Check.CURRENT
        }
    }

    /** Copies [path] to `<name>.v<found>-backup` (once; an existing copy is kept). */
    fun backupNewer(path: Path, found: Int): Path? = try {
        val target = path.resolveSibling("${path.fileName}.v$found-backup")
        if (!Files.exists(target) && Files.isRegularFile(path)) Files.copy(path, target)
        target
    } catch (_: Exception) {
        null
    }

    /**
     * Copies [files] into `backupRoot/<yyyy-MM-dd>/` once per day and keeps the newest [keep]
     * day folders. Files that don't exist are skipped. Never throws.
     * @return the folder written today, or null if nothing was written
     */
    fun dailyBackup(
        backupRoot: Path,
        files: List<Path>,
        today: LocalDate = LocalDate.now(ZoneId.systemDefault()),
        keep: Int = 7,
    ): Path? {
        return try {
            val existing = files.filter { Files.isRegularFile(it) && Files.size(it) > 0 }
            var written: Path? = null
            if (existing.isNotEmpty()) {
                val dayDir = backupRoot.resolve(today.toString())
                if (!Files.isDirectory(dayDir)) {
                    Files.createDirectories(dayDir)
                    for (f in existing) {
                        Files.copy(f, dayDir.resolve(f.fileName), StandardCopyOption.REPLACE_EXISTING)
                    }
                    written = dayDir
                }
            }
            prune(backupRoot, keep)
            written
        } catch (_: Exception) {
            null
        }
    }

    private val DAY = Regex("""\d{4}-\d{2}-\d{2}""")

    private fun prune(root: Path, keep: Int) {
        if (!Files.isDirectory(root)) return
        val days = Files.list(root).use { s ->
            s.filter { Files.isDirectory(it) && DAY.matches(it.fileName.toString()) }.toList()
        }.sortedByDescending { it.fileName.toString() }
        for (old in days.drop(keep.coerceAtLeast(1))) {
            Files.walk(old).use { w -> w.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) } }
        }
    }
}
