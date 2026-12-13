package com.blazepack.alldrops.core

import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * Crash-safe save files. Writes go to a temp file that is then moved over the target,
 * so a crash mid-write never leaves a half-written progress.json. Unreadable files are
 * copied aside before the store starts fresh, so the next save cannot destroy them.
 */
object SafeFiles {

    sealed interface ReadResult {
        data object Missing : ReadResult
        data class Ok(val text: String) : ReadResult
        data class Failed(val error: Exception) : ReadResult
    }

    fun read(path: Path): ReadResult = try {
        if (!Files.isRegularFile(path)) ReadResult.Missing
        else ReadResult.Ok(Files.readString(path, StandardCharsets.UTF_8))
    } catch (e: Exception) {
        ReadResult.Failed(e)
    }

    @Throws(IOException::class)
    fun writeAtomic(path: Path, text: String) {
        path.parent?.let { Files.createDirectories(it) }
        val tmp = path.resolveSibling("${path.fileName}.tmp")
        Files.writeString(tmp, text, StandardCharsets.UTF_8)
        try {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    /**
     * Copies an unreadable file to `<name>.corrupt-<timestamp>` next to it.
     * @return the backup path, or null if there was nothing to back up or the copy failed
     */
    fun backupCorrupt(path: Path, now: Long = System.currentTimeMillis()): Path? = try {
        if (!Files.isRegularFile(path)) null
        else path.resolveSibling("${path.fileName}.corrupt-$now").also {
            Files.copy(path, it, StandardCopyOption.REPLACE_EXISTING)
        }
    } catch (_: Exception) {
        null
    }
}
