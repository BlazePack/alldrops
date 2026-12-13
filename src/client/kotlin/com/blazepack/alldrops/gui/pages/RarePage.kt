package com.blazepack.alldrops.gui.pages

import com.blazepack.alldrops.gui.layout.HitMap
import com.blazepack.alldrops.gui.layout.Rect
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor

/**
 * One sidebar entry. Category entries are built from the catalog's index.json at runtime,
 * so the sidebar and the Overview chips always match the data (they used to be a hardcoded
 * enum that drifted from the catalog).
 */
data class NavItem(val label: String, val kind: Kind, val categoryId: String? = null) {
    enum class Kind { OVERVIEW, HISTORY, CATEGORY, STATS, SETTINGS }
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
    /** Opens the expanded details view, animating out of [from] (the clicked card's rect). */
    val openDetail: (com.blazepack.alldrops.catalog.DropEntry, Rect) -> Unit = { _, _ -> },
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
