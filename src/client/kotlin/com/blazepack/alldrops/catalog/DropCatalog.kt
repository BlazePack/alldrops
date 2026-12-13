package com.blazepack.alldrops.catalog

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.core.DropNames
import com.google.gson.Gson
import com.google.gson.JsonObject
import net.fabricmc.loader.api.FabricLoader
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets

/**
 * Fields stay nullable because JSON can hold explicit nulls or omit fields;
 * [normalized] fills defaults after parsing.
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

data class CategoryInfo(val id: String, val label: String, val description: String? = null)

/**
 * Per-item facts from the NEU item repository (data/drops/item_meta.json, built by
 * scripts/catalog/build_catalog.py): in-game lore lines (with § colour codes), the vanilla
 * material used as an icon fallback, and the wiki page.
 */
data class ItemMeta(
    val lore: List<String>? = null,
    val material: String? = null,
    val damage: Int? = null,
    val wiki: String? = null,
    /** Modern item model id (e.g. `minecraft:kelp`, `hypixel_skyblock:item/...`), for the 3D view. */
    val model: String? = null,
    /** Player-head skin (base64 "textures" property value). */
    val skull: String? = null,
    /** Leather dye colour (RGB). */
    val color: Int? = null,
    val glint: Boolean? = null,
)

object DropCatalog {
    private val gson = Gson()
    private val byId = linkedMapOf<String, DropEntry>()
    private val byCategory = linkedMapOf<String, MutableList<DropEntry>>()
    private val categoryLabels = linkedMapOf<String, String>()
    private val catalogIndex = HashMap<String, Int>()
    private val nameIndex = HashMap<String, String>() // DropNames.key(display / alias) -> id
    private val errors = mutableListOf<String>()
    private val categoryDescriptions = HashMap<String, String>()
    private var meta: Map<String, ItemMeta> = emptyMap()

    /** Old (wrong) catalog ids -> real SkyBlock ids, from index.json `renamedIds`. Used to migrate saves. */
    var renamedIds: Map<String, String> = emptyMap()
        private set

    /** Human-readable problems from the last load (missing files, bad entries). Shown in the GUI. */
    val loadErrors: List<String> get() = errors.toList()

    fun load() {
        byId.clear()
        byCategory.clear()
        categoryLabels.clear()
        catalogIndex.clear()
        nameIndex.clear()
        errors.clear()
        categoryDescriptions.clear()
        meta = emptyMap()
        renamedIds = emptyMap()

        val indexStream = openResource("data/alldrops/drops/index.json")
            ?: openDevFallback("index.json")
        if (indexStream == null) {
            error("Drop catalog index.json not found")
            return
        }

        try {
            indexStream.use { stream ->
                val index = gson.fromJson(InputStreamReader(stream, StandardCharsets.UTF_8), JsonObject::class.java)
                val categories = index?.getAsJsonArray("categories")
                if (categories == null) {
                    error("index.json has no categories array")
                    return
                }
                index.getAsJsonObject("renamedIds")?.let { obj ->
                    renamedIds = obj.entrySet().mapNotNull { (k, v) -> v.takeIf { it.isJsonPrimitive }?.asString?.let { k to it } }.toMap()
                }
                for (el in categories) {
                    val obj = el.takeIf { it.isJsonObject }?.asJsonObject ?: continue
                    val file = obj.get("file")?.takeIf { it.isJsonPrimitive }?.asString ?: continue
                    val label = obj.get("label")?.takeIf { it.isJsonPrimitive }?.asString
                    loadCategory(file, label)
                }
            }
        } catch (e: Exception) {
            AllDropsClient.LOGGER.error("Failed to load drop catalog index", e)
            error("index.json could not be read: ${e.message}")
            return
        }

        loadMeta()
        AllDropsClient.LOGGER.info("Loaded {} drop entries ({} problems)", byId.size, errors.size)
    }

    private fun loadMeta() {
        val stream = openResource("data/alldrops/drops/item_meta.json") ?: openDevFallback("item_meta.json") ?: run {
            error("item_meta.json not found — details view will have no lore")
            return
        }
        try {
            stream.use {
                val root = gson.fromJson(InputStreamReader(it, StandardCharsets.UTF_8), JsonObject::class.java) ?: return
                val out = HashMap<String, ItemMeta>(root.size() * 2)
                for ((id, el) in root.entrySet()) {
                    runCatching { gson.fromJson(el, ItemMeta::class.java) }.getOrNull()?.let { m -> out[id] = m }
                }
                meta = out
            }
        } catch (e: Exception) {
            error("item_meta.json could not be read: ${e.message}")
        }
    }

    fun meta(id: String): ItemMeta? = meta[id]
    fun description(category: String): String? = categoryDescriptions[category]

    private fun error(msg: String) {
        errors += msg
        AllDropsClient.LOGGER.warn("Catalog: {}", msg)
    }

    /**
     * Each entry is parsed on its own, so one malformed entry no longer drops
     * the whole category file (Gson used to fail the full file on any type mismatch).
     */
    private fun loadCategory(fileName: String, indexLabel: String?) {
        val stream = openResource("data/alldrops/drops/$fileName")
            ?: openDevFallback(fileName)
            ?: run {
                error("Missing catalog file $fileName")
                return
            }
        try {
            stream.use {
                val root = gson.fromJson(InputStreamReader(it, StandardCharsets.UTF_8), JsonObject::class.java)
                    ?: run {
                        error("$fileName is empty")
                        return
                    }
                val categoryKey = root.get("category")?.takeIf { e -> e.isJsonPrimitive }?.asString
                    ?: fileName.removeSuffix(".json")
                categoryLabels.putIfAbsent(
                    categoryKey,
                    indexLabel ?: root.get("label")?.takeIf { e -> e.isJsonPrimitive }?.asString
                        ?: categoryKey.replaceFirstChar { c -> c.titlecase() },
                )
                root.get("description")?.takeIf { e -> e.isJsonPrimitive }?.asString?.let { d -> categoryDescriptions[categoryKey] = d }
                val list = byCategory.getOrPut(categoryKey) { mutableListOf() }
                val entries = root.getAsJsonArray("entries") ?: return
                for ((i, el) in entries.withIndex()) {
                    val raw = try {
                        gson.fromJson(el, DropEntry::class.java)
                    } catch (e: Exception) {
                        error("$fileName entry #$i is malformed: ${e.message}")
                        null
                    }
                    // The file's category wins over a missing/mistyped per-entry category.
                    val entry = raw?.copy(category = raw.category ?: categoryKey)?.normalized()
                    if (entry == null) {
                        if (raw != null) error("$fileName entry #$i has no id or name")
                        continue
                    }
                    if (byId.containsKey(entry.safeId)) {
                        AllDropsClient.LOGGER.debug("Skipping duplicate catalog id {} in {}", entry.safeId, fileName)
                        continue
                    }
                    catalogIndex[entry.safeId] = byId.size
                    byId[entry.safeId] = entry
                    list += entry
                    indexName(entry.safeName, entry.safeId)
                    entry.safeAliases.forEach { alias -> indexName(alias, entry.safeId) }
                }
            }
        } catch (e: Exception) {
            AllDropsClient.LOGGER.error("Failed to load drop catalog file {}", fileName, e)
            error("$fileName could not be read: ${e.message}")
        }
    }

    private fun indexName(name: String, id: String) {
        val key = DropNames.key(name)
        if (key.isEmpty()) return
        val existing = nameIndex.putIfAbsent(key, id)
        if (existing != null && existing != id) {
            AllDropsClient.LOGGER.warn("Catalog name '{}' maps to both {} and {}; keeping {}", name, existing, id, existing)
        }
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

    /** Resolves a chat display name (formatting, parentheses, quantities, "Pet" suffix tolerated). */
    fun resolveByChatName(rawName: String): DropEntry? {
        for (key in DropNames.candidates(rawName)) {
            val id = nameIndex[key] ?: continue
            return byId[id]
        }
        return null
    }

    fun entryCount(): Int = byId.size
    fun categoryCount(): Int = byCategory.size

    /** Category ids in index.json order (matches the sidebar), not alphabetical. */
    fun categories(): Set<String> = byCategory.keys
    fun categoryInfos(): List<CategoryInfo> = byCategory.keys.map { CategoryInfo(it, label(it), categoryDescriptions[it]) }
    fun label(category: String): String = categoryLabels[category] ?: category.replaceFirstChar { it.titlecase() }
    fun entriesIn(category: String): List<DropEntry> = byCategory[category].orEmpty()
    fun all(): Collection<DropEntry> = byId.values
    fun get(id: String): DropEntry? = byId[id]

    /** Position in the shipped catalog; stable tie-breaker for sorting. */
    fun indexOf(id: String): Int = catalogIndex[id] ?: Int.MAX_VALUE

    /** Subgroups in catalog order (the order the JSON lists bosses / floors), not alphabetical. */
    fun subgroups(category: String): List<String> =
        entriesIn(category).map { it.safeSubgroup }.distinct()

    fun entriesInSubgroup(category: String, subgroup: String): List<DropEntry> =
        entriesIn(category).filter { it.safeSubgroup == subgroup }
}
