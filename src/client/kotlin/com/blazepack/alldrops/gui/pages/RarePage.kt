package com.blazepack.alldrops.gui.pages

import com.blazepack.alldrops.gui.layout.HitMap
import com.blazepack.alldrops.gui.layout.Rect
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor

enum class NavSection(
    val label: String,
    /** When set, opens CategoryBrowsePage for this catalog category. */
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
    MISC("Misc", "misc", Kind.CATEGORY),
    STATS("Stats"),
    SETTINGS("Settings"),
    ;

    enum class Kind { PAGE, CATEGORY }
}

/**
 * Everything a page needs for one frame. Pages draw, register click targets in [hits],
 * and may set [tooltip]; the screen draws the tooltip last so it sits above everything.
 */
class PageContext(
    val g: GuiGraphicsExtractor,
    val font: Font,
    val bounds: Rect,
    val mouseX: Int,
    val mouseY: Int,
    val hits: HitMap,
) {
    var tooltip: List<Pair<String, Int>>? = null

    fun hovered(r: Rect, clip: Rect? = null): Boolean {
        val mx = mouseX.toDouble()
        val my = mouseY.toDouble()
        return r.contains(mx, my) && (clip == null || clip.contains(mx, my))
    }
}

/** Keyboard keys pages react to, decoupled from GLFW codes so pages stay simple. */
enum class PageKey { UP, DOWN, PAGE_UP, PAGE_DOWN, HOME, END, SORT_NEXT, SORT_PREVIOUS, SORT_REVERSE, TOGGLE_MISSING }

interface RarePage {
    fun render(ctx: PageContext)

    fun mouseScrolled(mx: Double, my: Double, amount: Double, bounds: Rect): Boolean = false

    fun keyPressed(key: PageKey): Boolean = false

    /** Escape inside the page (e.g. leave a subgroup). Return false to let the screen close. */
    fun back(): Boolean = false
}
