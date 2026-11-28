package com.blazepack.alldrops.gui.pages

import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.input.MouseButtonEvent

enum class NavSection(
    val label: String,
    /** When set, Overview shows only this catalog category. */
    val categoryFilter: String? = null,
    val kind: Kind = Kind.PAGE,
) {
    OVERVIEW("Overview"),
    HISTORY("History"),
    SLAYERS("Slayers", "slayers", Kind.CATEGORY),
    DUNGEONS("Dungeons", "dungeons", Kind.CATEGORY),
    DYES("Dyes", "dyes", Kind.CATEGORY),
    FARMING("Farming", "farming", Kind.CATEGORY),
    FISHING("Fishing", "fishing", Kind.CATEGORY),
    MINING("Mining", "mining", Kind.CATEGORY),
    DIANA("Diana", "diana", Kind.CATEGORY),
    STATS("Stats"),
    SETTINGS("Settings"),
    ;

    enum class Kind { PAGE, CATEGORY }

    companion object {
        val categorySections: List<NavSection> = entries.filter { it.kind == Kind.CATEGORY }
    }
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
