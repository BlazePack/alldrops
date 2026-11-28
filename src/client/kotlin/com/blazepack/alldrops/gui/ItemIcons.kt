package com.blazepack.alldrops.gui

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.resources.Identifier
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/**
 * SkyBlock item icons bundled under assets/alldrops/textures/icons/.
 * Uses GUI_TEXTURED blit with explicit texture size (required on 26.x).
 */
object ItemIcons {
    private const val TEX = 64
    private val known = HashSet<String>()
    private val missing = HashSet<String>()

    fun textureKey(id: String): String =
        id.lowercase().replace(Regex("[^a-z0-9_.-]"), "_")

    fun location(id: String): Identifier =
        Identifier.fromNamespaceAndPath("alldrops", "textures/icons/${textureKey(id)}.png")

    fun hasBundled(id: String): Boolean {
        val key = textureKey(id)
        if (missing.contains(key)) return false
        if (known.contains(key)) return true
        val stream = ItemIcons::class.java.classLoader.getResourceAsStream("assets/alldrops/textures/icons/$key.png")
        if (stream != null) {
            stream.close()
            known += key
            return true
        }
        missing += key
        return false
    }

    /** Draw wiki icon when present; otherwise vanilla placeholder item. */
    fun draw(g: GuiGraphicsExtractor, id: String, category: String, x: Int, y: Int, size: Int = 16) {
        if (hasBundled(id)) {
            // pipeline, texture, x, y, u, v, width, height, textureWidth, textureHeight
            g.blit(RenderPipelines.GUI_TEXTURED, location(id), x, y, 0f, 0f, size, size, TEX, TEX)
        } else {
            g.item(forEntry(category, id), x, y)
        }
    }

    fun forCategory(category: String): ItemStack = ItemStack(
        when (category.lowercase()) {
            "slayers" -> Items.IRON_SWORD
            "dungeons" -> Items.WITHER_SKELETON_SKULL
            "dyes" -> Items.DYE.pink()
            "farming" -> Items.WHEAT
            "fishing" -> Items.FISHING_ROD
            "mining" -> Items.DIAMOND_PICKAXE
            "diana" -> Items.GOLD_INGOT
            "misc" -> Items.NETHER_STAR
            else -> Items.NETHER_STAR
        },
    )

    fun forEntry(category: String, id: String): ItemStack {
        val lower = id.lowercase()
        return ItemStack(
            when {
                lower.contains("recomb") -> Items.NETHER_STAR
                lower.contains("potato") -> Items.BAKED_POTATO
                lower.contains("dye") -> Items.DYE.pink()
                lower.contains("sword") || lower.contains("blade") || lower.contains("scythe") -> Items.DIAMOND_SWORD
                lower.contains("book") || lower.contains("chimera") || lower.contains("scroll") -> Items.ENCHANTED_BOOK
                lower.contains("pet") || lower.contains("yeti") || lower.contains("flying_fish") -> Items.BONE
                lower.contains("crop") || lower.contains("cropie") || lower.contains("squash") -> Items.WHEAT
                lower.contains("capacitor") || lower.contains("orb") -> Items.HEART_OF_THE_SEA
                lower.contains("core") || lower.contains("eye") -> Items.ENDER_EYE
                else -> forCategory(category).item
            },
        )
    }
}
