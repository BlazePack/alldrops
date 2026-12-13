package com.blazepack.alldrops.gui

import com.blazepack.alldrops.catalog.DropCatalog
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.resources.Identifier
import net.minecraft.world.item.Item
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/**
 * SkyBlock item icons bundled under assets/alldrops/textures/icons/ (64x64 PNGs,
 * fetched by scripts/catalog/fetch_icons.py).
 *
 * Root cause of the "tiny / blank icons" bug: icons were drawn with the blit overload that
 * copies a width x height *region* of the texture, so a 16 px icon showed only the top-left
 * 16x16 corner of the 64x64 image (mostly transparent). We now use the overload with a
 * separate region size, which scales the whole 64x64 image into the requested size.
 */
object ItemIcons {
    private const val TEX = 64
    private val known = HashSet<String>()
    private val missing = HashSet<String>()
    private val fallbackCache = HashMap<String, ItemStack>()

    fun textureKey(id: String): String =
        id.lowercase().replace(Regex("[^a-z0-9_.-]"), "_")

    fun location(id: String): Identifier =
        Identifier.fromNamespaceAndPath("alldrops", "textures/icons/${textureKey(id)}.png")

    fun hasBundled(id: String): Boolean {
        val key = textureKey(id)
        if (key in missing) return false
        if (key in known) return true
        val stream = ItemIcons::class.java.classLoader.getResourceAsStream("assets/alldrops/textures/icons/$key.png")
        if (stream != null) {
            stream.close()
            known += key
            return true
        }
        missing += key
        return false
    }

    /** Draws the item's icon scaled to [size] px; vanilla-material fallback when no icon exists. */
    fun draw(g: GuiGraphicsExtractor, id: String, category: String, x: Int, y: Int, size: Int = 16) {
        if (hasBundled(id)) {
            // pipeline, texture, x, y, u, v, width, height, regionWidth, regionHeight, textureWidth, textureHeight
            g.blit(RenderPipelines.GUI_TEXTURED, location(id), x, y, 0f, 0f, size, size, TEX, TEX, TEX, TEX)
        } else {
            // Item renders are always 16 px; centre them in the requested box.
            val off = ((size - 16) / 2).coerceAtLeast(0)
            g.item(fallback(id, category), x + off, y + off)
        }
    }

    /** NEU repo uses 1.8 item ids; map the ones that were renamed, then look them up in the registry. */
    private val legacyIds = mapOf(
        "skull" to "player_head", "dye" to "red_dye", "wool" to "white_wool", "log" to "oak_log", "log2" to "acacia_log",
        "stained_glass" to "white_stained_glass", "stained_hardened_clay" to "white_terracotta", "red_flower" to "poppy",
        "yellow_flower" to "dandelion", "golden_carrot" to "golden_carrot", "fireworks" to "firework_rocket",
        "firework_charge" to "firework_star", "speckled_melon" to "glistering_melon_slice", "melon" to "melon_slice",
        "reeds" to "sugar_cane", "netherbrick" to "nether_brick", "quartz" to "quartz", "boat" to "oak_boat",
        "sign" to "oak_sign", "wooden_door" to "oak_door", "carpet" to "white_carpet", "banner" to "white_banner",
        "leaves" to "oak_leaves", "sapling" to "oak_sapling", "planks" to "oak_planks", "fish" to "cod",
        "cooked_fish" to "cooked_cod", "potion" to "potion", "spawn_egg" to "pig_spawn_egg", "web" to "cobweb",
        "snow_layer" to "snow", "tallgrass" to "short_grass", "lit_pumpkin" to "jack_o_lantern", "map" to "map",
        "skull_item" to "player_head", "golden_rail" to "powered_rail", "slime" to "slime_block",
    )

    fun fallback(id: String, category: String): ItemStack = fallbackCache.getOrPut(id) {
        val raw = DropCatalog.meta(id)?.material?.removePrefix("minecraft:")
        val item: Item? = raw?.let { r ->
            val modern = legacyIds[r] ?: r
            Identifier.tryParse("minecraft:$modern")?.let { loc ->
                BuiltInRegistries.ITEM.getValue(loc).takeIf { it != Items.AIR }
            }
        }
        if (item != null) ItemStack(item) else forCategory(category)
    }

    fun forCategory(category: String): ItemStack = ItemStack(
        when (category.lowercase()) {
            "slayers" -> Items.IRON_SWORD
            "dungeons" -> Items.WITHER_SKELETON_SKULL
            "dyes" -> Items.DYE.pink()
            "farming" -> Items.WHEAT
            "foraging" -> Items.DIAMOND_AXE
            "fishing" -> Items.FISHING_ROD
            "mining" -> Items.DIAMOND_PICKAXE
            "diana" -> Items.GOLDEN_SHOVEL
            "combat" -> Items.DIAMOND_SWORD
            "events" -> Items.CAKE
            else -> Items.NETHER_STAR
        },
    )
}
