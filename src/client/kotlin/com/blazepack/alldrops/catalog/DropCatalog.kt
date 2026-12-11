package com.blazepack.alldrops.catalog

import com.blazepack.alldrops.AllDropsClient
import com.google.gson.Gson
import com.google.gson.JsonObject
import net.fabricmc.loader.api.FabricLoader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * Gson does not apply Kotlin default parameter values — missing JSON fields become null.
 * Keep list fields nullable and normalize after parse.
 */
data class DropEntry(
    val id: String? = null,
    val name: String? = null,
    val category: String? = null,
    val subgroup: String? = null,
    val rarity: String? = null,
    val sources: List<String>? = null,
    val chatAliases: List<String>? = null,
    val detect: String? = null,
    val notes: String? = null,
) {
    fun normalized(): DropEntry? {
        val safeId = id?.takeIf { it.isNotBlank() } ?: return null
        val safeName = name?.takeIf { it.isNotBlank() } ?: return null
        return DropEntry(
            id = safeId,
            name = safeName,
            category = category ?: "misc",
            subgroup = subgroup?.takeIf { it.isNotBlank() } ?: "Other",
            rarity = rarity ?: "UNKNOWN",
            sources = sources.orEmpty(),
            chatAliases = chatAliases.orEmpty(),
            detect = detect ?: "magic_find",
            notes = notes,
        )
    }

    val safeId: String get() = id.orEmpty()
    val safeName: String get() = name.orEmpty()
    val safeCategory: String get() = category ?: "misc"
    val safeSubgroup: String get() = subgroup ?: "Other"
    val safeRarity: String get() = rarity ?: "UNKNOWN"
    val safeSources: List<String> get() = sources.orEmpty()
    val safeAliases: List<String> get() = chatAliases.orEmpty()
    val safeDetect: String get() = detect ?: "magic_find"
}

data class CategoryFile(
    val category: String? = null,
    val label: String? = null,
    val description: String? = null,
    val entries: List<DropEntry>? = null,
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

        try {
            indexStream.use { stream ->
                val index = gson.fromJson(InputStreamReader(stream, StandardCharsets.UTF_8), JsonObject::class.java)
                val categories = index?.getAsJsonArray("categories")
                if (categories == null) {
                    AllDropsClient.LOGGER.warn("Drop catalog index missing categories array")
                    return
                }
                for (el in categories) {
                    val file = el.asJsonObject.get("file")?.asString ?: continue
                    loadCategory(file)
                }
            }
        } catch (e: Exception) {
            AllDropsClient.LOGGER.error("Failed to load drop catalog index", e)
            return
        }

        AllDropsClient.LOGGER.info("Loaded {} drop entries", byId.size)
    }

    private fun loadCategory(fileName: String) {
        val stream = openResource("data/alldrops/drops/$fileName")
            ?: openDevFallback(fileName)
            ?: run {
                AllDropsClient.LOGGER.warn("Missing drop catalog file: {}", fileName)
                return
            }
        try {
            stream.use {
                val cat = gson.fromJson(InputStreamReader(it, StandardCharsets.UTF_8), CategoryFile::class.java)
                    ?: return
                val categoryKey = cat.category ?: fileName.removeSuffix(".json")
                val list = byCategory.getOrPut(categoryKey) { mutableListOf() }
                for (raw in cat.entries.orEmpty()) {
                    val entry = raw.normalized() ?: continue
                    // One place only — first catalog file that owns the id wins
                    if (byId.containsKey(entry.safeId)) {
                        AllDropsClient.LOGGER.debug(
                            "Skipping duplicate catalog id {} in {} (already loaded)",
                            entry.safeId,
                            fileName,
                        )
                        continue
                    }
                    byId[entry.safeId] = entry
                    list += entry
                    indexName(entry.safeName, entry.safeId)
                    entry.safeAliases.forEach { alias -> indexName(alias, entry.safeId) }
                }
            }
        } catch (e: Exception) {
            AllDropsClient.LOGGER.error("Failed to load drop catalog file {}", fileName, e)
        }
    }

    private fun indexName(name: String, id: String) {
        if (name.isBlank()) return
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
    fun get(id: String): DropEntry? = byId[id]

    fun subgroups(category: String): List<String> =
        entriesIn(category).map { it.safeSubgroup }.distinct().sorted()

    fun entriesInSubgroup(category: String, subgroup: String): List<DropEntry> =
        entriesIn(category).filter { it.safeSubgroup == subgroup }
}
