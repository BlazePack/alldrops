package com.blazepack.alldrops.gui

import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/** Placeholder vanilla icons until NEU/SkyBlock item models are wired. */
object ItemIcons {
    private val pinkDye: ItemStack get() = ItemStack(Items.DYE.pink())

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
                lower.contains("pet") -> Items.BONE
                lower.contains("crop") || lower.contains("cropie") || lower.contains("squash") -> Items.WHEAT
                lower.contains("capacitor") || lower.contains("orb") -> Items.HEART_OF_THE_SEA
                lower.contains("core") || lower.contains("eye") -> Items.ENDER_EYE
                else -> forCategory(category).item
            },
        )
    }
}
