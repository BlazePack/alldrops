package com.blazepack.alldrops.gui.pages

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.gui.DropGrid
import com.blazepack.alldrops.gui.DropListModel
import com.blazepack.alldrops.gui.ItemIcons
import com.blazepack.alldrops.gui.layout.Grid
import com.blazepack.alldrops.gui.layout.Rect
import com.blazepack.alldrops.gui.layout.ScrollState
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.Motion
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.ProgressStore

/**
 * Category hub → subgroup cards → drop grid with sort.
 * Used for Slayers, Dungeons, Dyes, Farming, Fishing, Mining, Diana, Misc.
 *
 * Opening a group zooms its card out to fill the page, with the group's drops revealed inside
 * it and the hub dimming behind; going back shrinks the page into that same card. Cards rise in
 * one after another whenever a hub or a grid appears.
 */
class CategoryBrowsePage : RarePage {
    private var category: String = "slayers"
    private var title: String = "Slayers"
    private var subgroup: String? = null
    private val hubScroll = ScrollState()
    private val gridScroll = ScrollState()
    private var scrollArea = Rect(0, 0, 0, 0)

    /** A zoom between the hub and a group, from/into that group's card. */
    private class Transition(val entering: Boolean, val group: String, val card: Rect, val at: Long)

    private var transition: Transition? = null
    private val cardRects = HashMap<String, Rect>()
    private var hubAppearAt = System.currentTimeMillis()
    private var gridAppearAt = 0L
    private val model = DropListModel {
        val sg = subgroup
        if (sg == null) DropCatalog.entriesIn(category) else DropCatalog.entriesInSubgroup(category, sg)
    }

    companion object {
        private const val HUB_CARD_H = 66
        private const val HUB_MIN_W = 150
        private const val GAP = 8
        private const val ZOOM_IN_MS = 300f
        private const val ZOOM_OUT_MS = 260f
        private const val PAGE_BG = 0x151622
    }

    fun bind(category: String, title: String) {
        // The sort is a global, persisted preference now, so switching categories keeps it.
        if (this.category != category) {
            this.category = category
            subgroup = null
            hubScroll.reset()
            gridScroll.reset()
            model.missingOnly = false
            transition = null
            cardRects.clear()
        }
        this.title = title
        hubAppearAt = System.currentTimeMillis()
    }

    private fun enter(group: String, card: Rect) {
        subgroup = group
        gridScroll.reset()
        val now = System.currentTimeMillis()
        transition = Transition(entering = true, group = group, card = card, at = now)
        gridAppearAt = now + 120 // cards start rising while the zoom settles
    }

    override fun back(): Boolean {
        val group = subgroup ?: return false
        subgroup = null
        gridScroll.reset()
        val card = cardRects[group]
        transition = if (card != null) Transition(entering = false, group = group, card = card, at = System.currentTimeMillis()) else null
        return true
    }

    override fun render(ctx: PageContext) {
        val tr = transition
        val raw = tr?.let { (System.currentTimeMillis() - it.at) / if (it.entering) ZOOM_IN_MS else ZOOM_OUT_MS }
        if (tr == null || raw == null || raw >= 1f) {
            transition = null
            if (subgroup == null) renderHub(ctx) else renderGrid(ctx)
            return
        }
        val g = ctx.g
        val b = ctx.bounds
        val accent = RareTheme.categoryAccent(category)
        if (tr.entering) {
            val t = Draw.easeOutCubic(raw)
            backdrop(ctx) { renderHub(ctx) }
            g.fill(b.x - 4, b.y - 4, b.right + 4, b.bottom + 4, RareTheme.withAlpha(PAGE_BG, (230 * t).toInt()))
            val r = lerpRect(tr.card, b, t)
            portal(ctx, r, accent, 1f - t)
            g.enableScissor(r.x, r.y, r.right, r.bottom)
            renderGrid(ctx)
            g.disableScissor()
            g.fill(r.x, r.y, r.right, r.bottom, RareTheme.withAlpha(PAGE_BG, ((1f - t) * 255).toInt()))
        } else {
            val t = Draw.easeInOutCubic(raw)
            renderHub(ctx)
            g.fill(b.x - 4, b.y - 4, b.right + 4, b.bottom + 4, RareTheme.withAlpha(PAGE_BG, (230 * (1f - t)).toInt()))
            val r = lerpRect(b, tr.card, t)
            portal(ctx, r, accent, t)
            g.enableScissor(r.x, r.y, r.right, r.bottom)
            subgroup = tr.group
            backdrop(ctx) { renderGrid(ctx) }
            subgroup = null
            g.disableScissor()
            g.fill(r.x, r.y, r.right, r.bottom, RareTheme.withAlpha(PAGE_BG, (t * 255).toInt()))
        }
    }

    /** Draws [draw] for looks only: its click targets and tooltip are dropped. */
    private fun backdrop(ctx: PageContext, draw: () -> Unit) {
        val mark = ctx.hits.size
        val tip = ctx.tooltip
        draw()
        ctx.hits.truncate(mark)
        ctx.tooltip = tip
    }

    /** The zooming frame: page-coloured panel with an accent glow that is strongest near the card size. */
    private fun portal(ctx: PageContext, r: Rect, accent: Int, glow: Float) {
        val rgb = accent and 0xFFFFFF
        Draw.rfill(ctx.g, r.x - 3, r.y - 3, r.w + 6, r.h + 6, RareTheme.withAlpha(rgb, (18 + 30 * glow).toInt()))
        Draw.panel(ctx.g, r.x, r.y, r.w, r.h, RareTheme.withAlpha(PAGE_BG, 255), RareTheme.withAlpha(rgb, (120 + 120 * glow).toInt()))
    }

    private fun lerpRect(a: Rect, b: Rect, t: Float): Rect {
        fun l(x: Int, y: Int) = (x + (y - x) * t).toInt()
        return Rect(l(a.x, b.x), l(a.y, b.y), l(a.w, b.w), l(a.h, b.h))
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
        // Inset so a hovered card's lift isn't clipped at the top edge.
        val grid = Grid.fit(w - 6, HUB_MIN_W, HUB_CARD_H, GAP, maxCellW = Int.MAX_VALUE)
        hubScroll.update(grid.contentHeight(groups.size) + 8, area.h)
        val accent = RareTheme.categoryAccent(category)

        g.enableScissor(area.x, area.y, area.right, area.bottom)
        groups.forEachIndexed { i, name ->
            val cell = grid.cell(i, area.x + 3, area.y + 4 - hubScroll.offset)
            cardRects[name] = cell
            if (cell.bottom < area.y || cell.y > area.bottom) return@forEachIndexed
            val entries = DropCatalog.entriesInSubgroup(category, name)
            val gGot = entries.count { ProgressStore.isObtained(it.safeId) }
            val pct = if (entries.isEmpty()) 0f else gGot.toFloat() / entries.size
            val hovered = ctx.hovered(cell, area)
            val appear = Motion.appear(hubAppearAt, i, staggerMs = 35L)
            val h = Motion.hover("hub:$category:$name", hovered && appear >= 1f)
            val press = Motion.pressAmount(cell)
            // Rise in, lift on hover, sink a little on click.
            val dy = ((1f - appear) * 12).toInt() - Math.round(h * 2f) + Math.round(press * 2f)
            val r = Rect(cell.x, cell.y + dy, cell.w, cell.h)

            if (h > 0f) Draw.rfill(g, r.x - 4, r.y - 4, r.w + 8, r.h + 8, RareTheme.withAlpha(accent and 0xFFFFFF, (20 * h).toInt()))
            Draw.glowPanel(g, r.x, r.y, r.w, r.h, Draw.lerpColor(RareTheme.bgPanel, RareTheme.bgHover, h), accent)
            if (h > 0f) Draw.routline(g, r.x, r.y, r.w, r.h, RareTheme.withAlpha(accent and 0xFFFFFF, (200 * h).toInt()))
            Draw.textFit(g, font, name, r.x + 8, r.y + 8, r.w - 46, RareTheme.text)
            Draw.text(g, font, "$gGot / ${entries.size} items", r.x + 8, r.y + 21, RareTheme.textMuted)
            Draw.bar(g, r.x + 8, r.y + 36, r.w - 16, 8, pct, RareTheme.withAlpha(accent and 0xFFFFFF, (200 + 55 * h).toInt()))
            Draw.centered(g, font, "${(pct * 100).toInt()}%", r.right - 20, r.y + 8, accent)
            // The arrow slides forward on hover.
            Draw.text(g, font, "Open", r.x + 8, r.y + 51, Draw.lerpColor(RareTheme.cyan, RareTheme.text, h))
            Draw.text(g, font, "→", r.x + 8 + font.width("Open ") + Math.round(h * 4f), r.y + 51, Draw.lerpColor(RareTheme.cyan, accent, h))
            var ix = r.right - 8 - 14 * 3
            for ((k, entry) in entries.take(3).withIndex()) {
                // Preview icons hop up one after another on hover.
                val hop = Math.round(h * 2f * (1f - k * 0.25f))
                ItemIcons.draw(g, entry.safeId, entry.safeCategory, ix, r.y + 49 - hop, 12)
                ix += 14
            }
            if (appear < 1f) g.fill(r.x - 2, r.y - 2, r.right + 2, r.bottom + 2, RareTheme.withAlpha(PAGE_BG, ((1f - appear) * 255).toInt()))
            ctx.hits.add(cell, area) { button ->
                if (button != 0) return@add false
                enter(name, cell.intersect(area) ?: cell)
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
        DropGrid.grid(ctx, scrollArea, items, gridScroll, gridAppearAt)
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
