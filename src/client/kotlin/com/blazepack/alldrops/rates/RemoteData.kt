package com.blazepack.alldrops.rates

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.core.ModifierFile
import com.blazepack.alldrops.core.SafeFiles
import com.blazepack.alldrops.progress.SettingsStore
import com.google.gson.Gson
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Data that changes faster than releases (Vincent's yearly dye picks, drop-rate modifiers) is
 * downloaded from the repo's main branch, so a new SkyBlock year (every 5 days 4 hours) needs a
 * commit, not a new jar. The last good download is cached in config/alldrops/remote/ and used
 * offline; the copy inside the jar is the final fallback. See [com.blazepack.alldrops.core.DropModifiers.merge].
 */
object RemoteData {
    const val BASE_URL = "https://raw.githubusercontent.com/BlazePack/alldrops/main/data/drops/"
    private const val MODIFIERS = "modifiers.json"
    private const val REFRESH_HOURS = 6L
    private const val MAX_BYTES = 512 * 1024

    private val gson = Gson()
    private val cacheDir = FabricLoader.getInstance().configDir.resolve("alldrops/remote")
    private val http = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(8))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()
    private val executor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "alldrops-remote-data").apply { isDaemon = true }
    }

    /** When the last successful download happened (0 = never this session). */
    @Volatile
    var lastFetched: Long = 0L
        private set

    @Volatile
    var lastError: String? = null
        private set

    /** Applies the cached download now, then refreshes in the background every few hours. */
    fun start() {
        parse(SafeFiles.read(cacheDir.resolve(MODIFIERS)).let { (it as? SafeFiles.ReadResult.Ok)?.text })
            ?.let { DropRates.applyRemote(it) }
        executor.scheduleWithFixedDelay({ refresh() }, 5, REFRESH_HOURS * 3600, TimeUnit.SECONDS)
    }

    private fun refresh() {
        if (!SettingsStore.settings.remoteDataEnabled) return
        try {
            val text = download(BASE_URL + MODIFIERS)
            val file = parse(text) ?: throw IllegalStateException("not a modifiers file")
            SafeFiles.writeAtomic(cacheDir.resolve(MODIFIERS), text)
            lastFetched = System.currentTimeMillis()
            lastError = null
            Minecraft.getInstance().execute { DropRates.applyRemote(file) }
            AllDropsClient.LOGGER.info("Downloaded drop-rate data (Vincent years: {})", file.vincent?.keys?.sorted())
        } catch (e: Exception) {
            lastError = e.message ?: e.javaClass.simpleName
            AllDropsClient.LOGGER.warn("Drop-rate data download failed ({}); using cached or bundled copy", lastError)
        }
    }

    private fun download(url: String): String {
        val req = HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofSeconds(15))
            .header("User-Agent", AllDropsClient.USER_AGENT)
            .GET().build()
        val res = http.send(req, HttpResponse.BodyHandlers.ofString())
        if (res.statusCode() !in 200..299) throw IllegalStateException("HTTP ${res.statusCode()}")
        val body = res.body()
        if (body.length > MAX_BYTES) throw IllegalStateException("file too large")
        return body
    }

    private fun parse(text: String?): ModifierFile? {
        if (text.isNullOrBlank()) return null
        return try {
            gson.fromJson(text, ModifierFile::class.java)?.takeIf { it.modifiers != null || it.vincent != null }
        } catch (e: Exception) {
            AllDropsClient.LOGGER.warn("Ignoring unreadable drop-rate data", e)
            null
        }
    }
}
