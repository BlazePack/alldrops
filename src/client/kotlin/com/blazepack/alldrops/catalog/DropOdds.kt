package com.blazepack.alldrops.catalog

import com.blazepack.alldrops.AllDropsClient
import com.google.gson.Gson
import com.google.gson.JsonObject
import net.fabricmc.loader.api.FabricLoader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

data class DropOdd(
    val oneIn: Int,
    val per: String = "attempt",
) {
    val label: String get() = "1/$oneIn"
}

/** Wiki-style base odds for luck analysis. */
object DropOdds {
    private val gson = Gson()
    private val byId = linkedMapOf<String, DropOdd>()

    fun load() {
        byId.clear()
        val stream = openResource("data/alldrops/drops/odds.json")
            ?: openDevFallback("odds.json")
            ?: run {
                AllDropsClient.LOGGER.warn("Drop odds file not found — luck analysis will be limited")
                return
            }
        try {
            stream.use { input ->
                val root = gson.fromJson(InputStreamReader(input, StandardCharsets.UTF_8), JsonObject::class.java)
                val odds = root?.getAsJsonObject("odds") ?: return
                for ((id, el) in odds.entrySet()) {
                    val obj = el.asJsonObject
                    val oneIn = obj.get("oneIn")?.asInt ?: continue
                    if (oneIn <= 0) continue
                    val per = obj.get("per")?.asString ?: "attempt"
                    byId[id] = DropOdd(oneIn = oneIn, per = per)
                }
            }
            AllDropsClient.LOGGER.info("Loaded {} drop odds entries", byId.size)
        } catch (e: Exception) {
            AllDropsClient.LOGGER.error("Failed to load drop odds", e)
        }
    }

    fun get(id: String): DropOdd? = byId[id]

    fun all(): Map<String, DropOdd> = byId.toMap()

    private fun openResource(path: String) =
        DropOdds::class.java.classLoader.getResourceAsStream(path)

    private fun openDevFallback(fileName: String): java.io.InputStream? {
        val local = java.io.File("data/drops/$fileName")
        if (local.isFile) return local.inputStream()
        val fromGame = FabricLoader.getInstance().gameDir.resolve("../../data/drops/$fileName").normalize().toFile()
        return if (fromGame.isFile) fromGame.inputStream() else null
    }
}
