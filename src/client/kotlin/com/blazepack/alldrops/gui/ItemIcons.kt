package com.blazepack.alldrops.gui

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.resources.Identifier
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/**
 * SkyBlock item icons bundled from the Hypixel SkyBlock wiki (and crafthead for skulls).
 * Paths are lowercase Minecraft asset ids under assets/alldrops/textures/icons/.
 */
object ItemIcons {
    private val known = HashSet<String>()

    init {
        // Populate from classpath listing of bundled icons
        val url = ItemIcons::class.java.classLoader.getResource("assets/alldrops/textures/icons/")
        if (url != null && url.protocol == "file") {
            val dir = java.io.File(url.toURI())
            dir.list()?.forEach { name ->
                if (name.endsWith(".png")) known += name.removeSuffix(".png")
            }
        }
        // Also accept any id we can form — blit will no-op / pink-missing if absent; we still try.
    }

    fun textureKey(id: String): String =
        id.lowercase().replace(Regex("[^a-z0-9_.-]"), "_")

    fun location(id: String): Identifier =
        Identifier.fromNamespaceAndPath("alldrops", "textures/icons/${textureKey(id)}.png")

    fun hasBundled(id: String): Boolean {
        val key = textureKey(id)
        if (known.contains(key)) return true
        // Classpath probe (works from jar)
        val stream = ItemIcons::class.java.classLoader.getResourceAsStream("assets/alldrops/textures/icons/$key.png")
        if (stream != null) {
            stream.close()
            known += key
            return true
        }
        return false
    }

    /** Draw wiki icon when present; otherwise vanilla placeholder item. */
    fun draw(g: GuiGraphicsExtractor, id: String, category: String, x: Int, y: Int, size: Int = 16) {
        if (hasBundled(id)) {
            val loc = location(id)
            g.blit(loc, x, y, size, size, 0f, 0f, 1f, 1f)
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
            else -> Items.NETHER_STAR
        },
    )

    fun forEntry(category: String, id: String): ItemStack {
        val lower = id.lowercase()
        return ItemStack(
            when {
                lower.contains("dye") -> Items.DYE.pink()
                lower.contains("sword") || lower.contains("blade") || lower.contains("scythe") -> Items.DIAMOND_SWORD
                lower.contains("book") || lower.contains("chimera") -> Items.ENCHANTED_BOOK
                lower.contains("pet") || lower.contains("yeti") || lower.contains("flying_fish") -> Items.BONE
                lower.contains("crop") || lower.contains("cropie") || lower.contains("squash") -> Items.WHEAT
                lower.contains("capacitor") || lower.contains("orb") -> Items.HEART_OF_THE_SEA
                lower.contains("core") || lower.contains("eye") -> Items.ENDER_EYE
                else -> forCategory(category).item
            },
        )
    }
}
