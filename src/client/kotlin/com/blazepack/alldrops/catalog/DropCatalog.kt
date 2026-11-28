package com.blazepack.alldrops.catalog

import com.blazepack.alldrops.AllDropsClient
import com.google.gson.Gson
import com.google.gson.JsonObject
import net.fabricmc.loader.api.FabricLoader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

data class DropEntry(
    val id: String,
    val name: String,
    val category: String,
    val rarity: String,
    val sources: List<String> = emptyList(),
    val chatAliases: List<String> = emptyList(),
    val detect: String = "magic_find",
    val notes: String? = null,
)

data class CategoryFile(
    val category: String,
    val label: String,
    val description: String? = null,
    val entries: List<DropEntry> = emptyList(),
)

object DropCatalog {
    private val gson = Gson()
    private val byId = linkedMapOf<String, DropEntry>()
    private val byCategory = linkedMapOf<String, MutableList<DropEntry>>()
    private val nameIndex = HashMap<String, String>() // lowercase display / alias -> id

    fun load() {
        byId.clear()
        byCategory.clear()
        nameIndex.clear()

        val indexStream = openResource("data/alldrops/drops/index.json")
            ?: openDevFallback("index.json")
        if (indexStream == null) {
            AllDropsClient.LOGGER.warn("Drop catalog index not found — GUI will be empty until data is packaged")
            return
        }

        indexStream.use { stream ->
            val index = gson.fromJson(InputStreamReader(stream, StandardCharsets.UTF_8), JsonObject::class.java)
            val categories = index.getAsJsonArray("categories") ?: return
            for (el in categories) {
                val file = el.asJsonObject.get("file").asString
                loadCategory(file)
            }
        }

        AllDropsClient.LOGGER.info("Loaded {} drop entries", byId.size)
    }

    private fun loadCategory(fileName: String) {
        val stream = openResource("data/alldrops/drops/$fileName")
            ?: openDevFallback(fileName)
            ?: return
        stream.use {
            val cat = gson.fromJson(InputStreamReader(it, StandardCharsets.UTF_8), CategoryFile::class.java)
            val list = byCategory.getOrPut(cat.category) { mutableListOf() }
            for (entry in cat.entries) {
                if (byId.containsKey(entry.id)) {
                    // Same id can appear in source tab + dyes tab — keep first, still index aliases
                } else {
                    byId[entry.id] = entry
                    list += entry
                }
                indexName(entry.name, entry.id)
                entry.chatAliases.forEach { alias -> indexName(alias, entry.id) }
            }
        }
    }

    private fun indexName(name: String, id: String) {
        nameIndex[name.lowercase()] = id
    }

    private fun openResource(path: String) =
        DropCatalog::class.java.classLoader.getResourceAsStream(path)

    /** Dev fallback: read from repo data/drops when running without remapped resources. */
    private fun openDevFallback(fileName: String): java.io.InputStream? {
        val path = FabricLoader.getInstance().gameDir
            .resolve("../../data/drops/$fileName")
            .normalize()
        val alt = FabricLoader.getInstance().gameDir.parent?.resolve("data/drops/$fileName")
        val candidates = listOfNotNull(path, alt)
        for (p in candidates) {
            if (p.toFile().isFile) return p.toFile().inputStream()
        }
        // Workspace-relative when gradle run from repo root
        val local = java.io.File("data/drops/$fileName")
        return if (local.isFile) local.inputStream() else null
    }

    fun resolveByChatName(rawName: String): DropEntry? {
        val cleaned = rawName.trim().removePrefix("(").removeSuffix(")").trim()
        val id = nameIndex[cleaned.lowercase()] ?: return null
        return byId[id]
    }

    fun entryCount(): Int = byId.size
    fun categoryCount(): Int = byCategory.size
    fun categories(): Set<String> = byCategory.keys
    fun entriesIn(category: String): List<DropEntry> = byCategory[category].orEmpty()
    fun all(): Collection<DropEntry> = byId.values
}
