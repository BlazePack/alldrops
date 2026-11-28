package com.blazepack.alldrops.gui.pages

import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.input.MouseButtonEvent

enum class NavSection(val label: String) {
    OVERVIEW("Overview"),
    HISTORY("History"),
    SLAYER("Slayers"),
    STATS("Stats"),
    SETTINGS("Settings"),
}

interface RarePage {
    fun render(
        g: GuiGraphicsExtractor,
        font: Font,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        mouseX: Int,
        mouseY: Int,
    )

    fun mouseClicked(event: MouseButtonEvent, x: Int, y: Int, w: Int, h: Int): Boolean = false

    fun mouseScrolled(mx: Double, my: Double, sx: Double, sy: Double, x: Int, y: Int, w: Int, h: Int): Boolean = false
}
