package com.blazepack.alldrops.support

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.detect.DropDetector
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore
import com.blazepack.alldrops.progress.SettingsStore
import com.blazepack.alldrops.rates.DropRates
import com.blazepack.alldrops.rates.RemoteData
import com.google.gson.GsonBuilder
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Bug reports. [export] writes one zip to config/alldrops/reports/ with versions, installed
 * mods, AllDrops settings and state, and only the AllDrops lines (plus their stack traces) from
 * logs/latest.log, so nothing else from the player's chat or log leaves their computer.
 * [issueUrl] opens a GitHub issue with the basics filled in; the player attaches the zip.
 */
object BugReport {
    const val ISSUES = "https://github.com/BlazePack/alldrops/issues/new"
    private const val MAX_LOG_LINES = 3000
    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val reportsDir: Path = FabricLoader.getInstance().configDir.resolve("alldrops/reports")

    /** Short environment summary, also used to prefill the GitHub issue. */
    fun summary(): String {
        val loader = FabricLoader.getInstance()
        fun ver(id: String) = loader.getModContainer(id).map { it.metadata.version.friendlyString }.orElse("not installed")
        return buildString {
            appendLine("AllDrops: ${AllDropsClient.VERSION}")
            appendLine("Minecraft: ${ver("minecraft")} · Fabric Loader: ${ver("fabricloader")} · Fabric API: ${ver("fabric-api")} · Kotlin: ${ver("fabric-language-kotlin")}")
            appendLine("Java: ${System.getProperty("java.version")} · OS: ${System.getProperty("os.name")} ${System.getProperty("os.arch")}")
            appendLine("Other mods: ${loader.allMods.size} installed (full list in the report zip)")
        }
    }

    private fun state(): String = buildString {
        val mc = Minecraft.getInstance()
        val server = mc.currentServer
        appendLine("Server: " + when {
            server == null -> "none / singleplayer"
            DropDetector.onHypixel() -> "Hypixel (${server.ip})"
            else -> "another server"
        })
        appendLine("Counting drops here: ${DropDetector.onHypixel()}")
        appendLine("Active SkyBlock profile: ${ProgressStore.activeProfileName ?: "?"} (${ProgressStore.activeProfileId})")
        appendLine("Obtained items: ${ProgressStore.obtainedCount()} · History rows: ${DropHistoryStore.all().size}")
        appendLine("Catalog: ${DropCatalog.entryCount()} items · problems: ${DropCatalog.loadErrors.take(10)}")
        appendLine("Load problems: progress=${ProgressStore.loadProblem} history=${DropHistoryStore.loadProblem}")
        appendLine("Prices: ${PriceStore.statusLine()}")
        appendLine("Vincent years known: ${DropRates.vincentYears()} · remote data error: ${RemoteData.lastError}")
    }

    private fun modList(): String = FabricLoader.getInstance().allMods
        .map { "${it.metadata.id} ${it.metadata.version.friendlyString}" }
        .sorted()
        .joinToString("\n")

    /** AllDrops lines from latest.log, each followed by its stack trace if it has one. */
    private fun ourLogLines(): String {
        val log = FabricLoader.getInstance().gameDir.resolve("logs/latest.log")
        if (!Files.isRegularFile(log)) return "(logs/latest.log not found)"
        val out = ArrayList<String>()
        var inTrace = false
        Files.newBufferedReader(log, StandardCharsets.UTF_8).useLines { lines ->
            for (line in lines) {
                val ours = line.contains("AllDrops", ignoreCase = true) || line.contains("RareTrack") ||
                    line.contains("com.blazepack.alldrops")
                val trace = line.startsWith("\tat ") || line.startsWith("Caused by:") || line.startsWith("\t... ")
                if (ours || (inTrace && trace)) {
                    out += line
                    inTrace = true
                } else if (!trace) {
                    inTrace = false
                }
            }
        }
        return out.takeLast(MAX_LOG_LINES).joinToString("\n").ifEmpty { "(no AllDrops lines in this session's log)" }
    }

    /** Writes the report zip and returns its path. Runs on the calling thread (it's fast). */
    fun export(): Path {
        Files.createDirectories(reportsDir)
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"))
        val zip = reportsDir.resolve("alldrops-report-$stamp.zip")
        ZipOutputStream(Files.newOutputStream(zip)).use { z ->
            fun put(name: String, text: String) {
                z.putNextEntry(ZipEntry(name))
                z.write(text.toByteArray(StandardCharsets.UTF_8))
                z.closeEntry()
            }
            put("summary.txt", summary() + "\n" + runCatching { state() }.getOrElse { "state unavailable: $it" })
            put("mods.txt", modList())
            put("settings.json", gson.toJson(SettingsStore.settings))
            put("alldrops-log.txt", runCatching { ourLogLines() }.getOrElse { "could not read the log: $it" })
        }
        AllDropsClient.LOGGER.info("Wrote bug report {}", zip)
        return zip
    }

    /** A new GitHub issue with the environment filled in. */
    fun issueUrl(): String {
        val body = "**What happened?**\n\n\n**What did you expect?**\n\n\n**Chat line(s) involved, if any:**\n\n\n" +
            "**Report zip:** attach the file from `/alldrops report` (config/alldrops/reports)\n\n```\n${summary()}```\n"
        fun enc(s: String) = URLEncoder.encode(s, StandardCharsets.UTF_8)
        return "$ISSUES?labels=bug&title=${enc("[Bug] ")}&body=${enc(body)}"
    }
}
