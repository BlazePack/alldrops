package com.blazepack.alldrops.gui.theme

import net.minecraft.util.ARGB

/** RareTrack visual tokens — obsidian / purple / gold / cyan. */
object RareTheme {
    val bg = rgb(0x11121B)
    val bgRaised = rgb(0x181925)
    val bgPanel = rgb(0x1C1E2C)
    val bgCard = rgb(0x22243A)
    val bgCardDim = rgb(0x171828)
    val bgHover = rgb(0x2A2D45)

    val purple = rgb(0xA875FF)
    val purpleDim = rgb(0x6B4AA8)
    val gold = rgb(0xFFD36B)
    val cyan = rgb(0x68DFFF)
    val green = rgb(0x5CFF9A)
    val orange = rgb(0xFF9B4A)
    val red = rgb(0xFF6B7A)

    val text = rgb(0xF2F3F8)
    val textMuted = rgb(0x9AA0B5)
    // Raised from 0x6B7188 (3.1:1 on cards) to stay at or above ~4.5:1 on panels for readability.
    val textDim = rgb(0x8A90A8)
    val border = rgb(0x2E3148)
    val borderGlow = purple

    val sidebarW = 118
    val headerH = 28
    val navItemH = 16
    val pad = 10

    fun rgb(hex: Int): Int = ARGB.opaque(hex and 0xFFFFFF)

    fun withAlpha(hex: Int, alpha: Int): Int =
        ARGB.color(alpha.coerceIn(0, 255), (hex shr 16) and 0xFF, (hex shr 8) and 0xFF, hex and 0xFF)

    fun rarityColor(rarity: String): Int = when (rarity.uppercase()) {
        "COMMON" -> rgb(0xFFFFFF)
        "UNCOMMON" -> rgb(0x55FF55)
        "RARE" -> rgb(0x5555FF)
        "EPIC" -> purple
        "LEGENDARY" -> gold
        "MYTHIC" -> rgb(0xFF55FF)
        "DIVINE" -> cyan
        "SPECIAL" -> red
        else -> textMuted
    }

    fun categoryAccent(category: String): Int = when (category.lowercase()) {
        "slayers" -> orange
        "dungeons" -> red
        "dyes" -> purple
        "farming" -> green
        "foraging" -> green
        "fishing" -> cyan
        "mining" -> gold
        "diana" -> gold
        "combat" -> red
        "events" -> green
        "misc" -> cyan
        else -> purple
    }
}
