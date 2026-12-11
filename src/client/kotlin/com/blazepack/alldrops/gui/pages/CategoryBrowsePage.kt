package com.blazepack.alldrops.gui.pages

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.gui.DropGrid
import com.blazepack.alldrops.gui.DropListModel
import com.blazepack.alldrops.gui.ItemIcons
import com.blazepack.alldrops.gui.layout.Grid
import com.blazepack.alldrops.gui.layout.Rect
import com.blazepack.alldrops.gui.layout.ScrollState
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.ProgressStore

/**
 * Category hub → subgroup cards → drop grid with sort.
 * Used for Slayers, Dungeons, Dyes, Farming, Fishing, Mining, Diana, Misc.
 */
class CategoryBrowsePage : RarePage {
    private var category: String = "slayers"
    private var title: String = "Slayers"
    private var subgroup: String? = null
    private val hubScroll = ScrollState()
    private val gridScroll = ScrollState()
    private var scrollArea = Rect(0, 0, 0, 0)
    private val model = DropListModel {
        val sg = subgroup
        if (sg == null) DropCatalog.entriesIn(category) else DropCatalog.entriesInSubgroup(category, sg)
    }

    companion object {
        private const val HUB_CARD_H = 66
        private const val HUB_MIN_W = 150
        private const val GAP = 8
    }

    fun bind(category: String, title: String) {
        // The sort is a global, persisted preference now, so switching categories keeps it.
        if (this.category != category) {
            this.category = category
            subgroup = null
            hubScroll.reset()
            gridScroll.reset()
            model.missingOnly = false
        }
        this.title = title
    }

    override fun back(): Boolean {
        if (subgroup == null) return false
        subgroup = null
        gridScroll.reset()
        return true
    }

    override fun render(ctx: PageContext) {
        if (subgroup == null) renderHub(ctx) else renderGrid(ctx)
    }

    private fun renderHub(ctx: PageContext) {
        val g = ctx.g
        val font = ctx.font
        val (x, y, w, h) = ctx.bounds
        val all = DropCatalog.entriesIn(category)
        val got = all.count { ProgressStore.isObtained(it.safeId) }

        Draw.text(g, font, title, x, y, RareTheme.gold)
        Draw.textFit(g, font, "Choose a group", x + font.width(title) + 8, y, w - font.width(title) - 8, RareTheme.textMuted)
        Draw.text(g, font, "$got / ${all.size} collected", x, y + 12, RareTheme.textDim)

        val groups = DropCatalog.subgroups(category)
        if (groups.isEmpty()) {
            Draw.text(g, font, "No drops in this category", x, y + 30, RareTheme.textMuted)
            return
        }

        val area = Rect(x, y + 26, w, (h - 26).coerceAtLeast(0))
        scrollArea = area
        val grid = Grid.fit(w, HUB_MIN_W, HUB_CARD_H, GAP, maxCellW = Int.MAX_VALUE)
        hubScroll.update(grid.contentHeight(groups.size), area.h)
        val accent = RareTheme.categoryAccent(category)

        g.enableScissor(area.x, area.y, area.right, area.bottom)
        groups.forEachIndexed { i, name ->
            val r = grid.cell(i, area.x, area.y - hubScroll.offset)
            if (r.bottom < area.y || r.y > area.bottom) return@forEachIndexed
            val entries = DropCatalog.entriesInSubgroup(category, name)
            val gGot = entries.count { ProgressStore.isObtained(it.safeId) }
            val pct = if (entries.isEmpty()) 0f else gGot.toFloat() / entries.size
            val hovered = ctx.hovered(r, area)

            Draw.glowPanel(g, r.x, r.y, r.w, r.h, if (hovered) RareTheme.bgHover else RareTheme.bgPanel, accent)
            Draw.textFit(g, font, name, r.x + 8, r.y + 8, r.w - 46, RareTheme.text)
            Draw.text(g, font, "$gGot / ${entries.size} items", r.x + 8, r.y + 21, RareTheme.textMuted)
            Draw.bar(g, r.x + 8, r.y + 36, r.w - 16, 8, pct, RareTheme.withAlpha(accent and 0xFFFFFF, 200))
            Draw.centered(g, font, "${(pct * 100).toInt()}%", r.right - 20, r.y + 8, accent)
            Draw.text(g, font, "Open →", r.x + 8, r.y + 51, if (hovered) RareTheme.text else RareTheme.cyan)
            var ix = r.right - 8 - 14 * 3
            for (entry in entries.take(3)) {
                ItemIcons.draw(g, entry.safeId, entry.safeCategory, ix, r.y + 49, 12)
                ix += 14
            }
            ctx.hits.add(r, area) { button ->
                if (button != 0) return@add false
                subgroup = name
                gridScroll.reset()
                true
            }
        }
        g.disableScissor()
        DropGrid.scrollbar(ctx, area, hubScroll)
    }

    private fun renderGrid(ctx: PageContext) {
        val g = ctx.g
        val font = ctx.font
        val (x, y, w, h) = ctx.bounds

        val back = Rect(x, y, font.width("← Back") + 10, 14)
        DropGrid.chip(ctx, back, "← Back", false, RareTheme.cyan)
        ctx.hits.add(back) { _ -> back() }
        if (ctx.hovered(back)) ctx.tooltip = listOf("Back to groups (Esc)" to RareTheme.text)

        val items = model.items(subgroup)
        val got = items.count { ProgressStore.isObtained(it.safeId) }
        val countLabel = "$got/${items.size}"
        Draw.text(g, font, countLabel, x + w - font.width(countLabel), y + 3, RareTheme.textMuted)
        Draw.textFit(
            g, font, subgroup ?: title, back.right + 8, y + 3,
            w - back.w - font.width(countLabel) - 16, RareTheme.gold,
        )

        val toolbarH = DropGrid.toolbar(ctx, x, y + 18, w, model) { gridScroll.reset() }
        val top = y + 18 + toolbarH + 6
        scrollArea = Rect(x, top, w, (y + h - top).coerceAtLeast(0))
        DropGrid.grid(ctx, scrollArea, items, gridScroll)
    }

    private fun activeScroll() = if (subgroup == null) hubScroll else gridScroll

    override fun mouseScrolled(mx: Double, my: Double, amount: Double, bounds: Rect): Boolean {
        if (!scrollArea.contains(mx, my)) return false
        activeScroll().wheel(amount)
        return true
    }

    override fun keyPressed(key: PageKey): Boolean {
        val s = activeScroll()
        val step = if (subgroup == null) HUB_CARD_H + GAP else DropGrid.CARD_H + DropGrid.GAP
        return when (key) {
            PageKey.DOWN -> { s.scrollBy(step); true }
            PageKey.UP -> { s.scrollBy(-step); true }
            PageKey.PAGE_DOWN -> { s.page(1); true }
            PageKey.PAGE_UP -> { s.page(-1); true }
            PageKey.HOME -> { s.home(); true }
            PageKey.END -> { s.end(); true }
            else -> subgroup != null && model.handleKey(key) { gridScroll.reset() }
        }
    }
}
