package com.blazepack.alldrops.gui.pages

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.gui.DropGrid
import com.blazepack.alldrops.gui.DropListModel
import com.blazepack.alldrops.gui.ItemIcons
import com.blazepack.alldrops.gui.layout.Flow
import com.blazepack.alldrops.gui.layout.Rect
import com.blazepack.alldrops.gui.layout.ScrollState
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.Motion
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore

class OverviewPage : RarePage {
    private var filterCategory: String? = null
    private val scroll = ScrollState()
    private val model = DropListModel {
        val cat = filterCategory
        if (cat == null) DropCatalog.all().toList() else DropCatalog.entriesIn(cat)
    }
    private var gridArea = Rect(0, 0, 0, 0)
    private var appearAt = System.currentTimeMillis()

    companion object {
        private const val TOP_H = 86
        private const val RECENT_H = 46
    }

    fun reset() {
        appearAt = System.currentTimeMillis()
        filterCategory = null
        scroll.reset()
    }

    override fun render(ctx: PageContext) {
        val g = ctx.g
        val font = ctx.font
        val b = ctx.bounds
        val (x, y, w, h) = b

        if (DropCatalog.entryCount() == 0) {
            Draw.text(g, font, "Drop catalog failed to load", x, y, RareTheme.red)
            DropCatalog.loadErrors.take(6).forEachIndexed { i, e ->
                Draw.textFit(g, font, e, x, y + 14 + i * 11, w, RareTheme.textMuted)
            }
            return
        }

        val scope = filterCategory?.let { DropCatalog.entriesIn(it) } ?: DropCatalog.all()
        val total = scope.size
        val got = scope.count { ProgressStore.isObtained(it.safeId) }
        val pct = if (total == 0) 0f else got.toFloat() / total

        // Header: ring + stat cards. Stat cards collapse to fewer columns when narrow.
        val compact = h < 200
        val topH = if (compact) 40 else TOP_H
        if (!compact) {
            Draw.glowPanel(g, x, y, TOP_H, TOP_H, RareTheme.bgPanel, RareTheme.purple)
            Draw.progressRing(g, x + TOP_H / 2, y + TOP_H / 2 - 4, 28, pct, RareTheme.border, RareTheme.purple, 4)
            Draw.centered(g, font, "${(pct * 1000).toInt() / 10.0}%", x + TOP_H / 2, y + TOP_H / 2 - 8, RareTheme.text)
            Draw.centered(g, font, "$got/$total", x + TOP_H / 2, y + TOP_H / 2 + 4, RareTheme.textMuted)
        }
        val statsX = if (compact) x else x + TOP_H + 8
        val statsW = x + w - statsX
        val stats = listOf(
            Triple("Collected", "$got / $total", RareTheme.purple),
            Triple("Drops logged", DropHistoryStore.all().size.toString(), RareTheme.gold),
            Triple("Live drop value", PriceStore.format(PriceStore.totalHistoryValue()), RareTheme.cyan),
            Triple("Collection value", PriceStore.format(PriceStore.totalObtainedValue()), RareTheme.green),
        ).let { if (compact) it else it.drop(1) }
        val cols = ((statsW + 4) / (72 + 4)).coerceIn(1, stats.size)
        val cardW = (statsW - 4 * (cols - 1)) / cols
        stats.take(cols).forEachIndexed { i, (title, value, accent) ->
            val cx = statsX + i * (cardW + 4)
            Draw.panel(g, cx, y, cardW, 36, RareTheme.bgPanel, accent)
            Draw.textFit(g, font, title, cx + 6, y + 7, cardW - 10, RareTheme.textMuted)
            Draw.textFit(g, font, value, cx + 6, y + 20, cardW - 10, RareTheme.text)
        }
        if (!compact) {
            Draw.panel(g, statsX, y + 42, statsW, 22, RareTheme.bgRaised, RareTheme.border)
            Draw.textFit(
                g, font, "Obtained $got · Missing ${total - got}", statsX + 6, y + 49, statsW - 12, RareTheme.textMuted,
            )
            Draw.textFit(g, font, PriceStore.statusLine(), statsX, y + 70, statsW, priceColor())
        }

        // Category chips wrap instead of running off the panel.
        val chipY = y + topH + 6
        val cats = listOf<Pair<String?, String>>(null to "All") + DropCatalog.categoryInfos().map { it.id to it.label }
        val chipRects = Flow.layout(cats.map { font.width(it.second) + 10 }, x, chipY, w, 14)
        cats.forEachIndexed { i, (id, label) ->
            val r = chipRects[i]
            DropGrid.chip(ctx, r, label, filterCategory == id, id?.let(RareTheme::categoryAccent) ?: RareTheme.purple)
            ctx.hits.add(r) { _ ->
                if (filterCategory != id) appearAt = System.currentTimeMillis()
                filterCategory = id
                scroll.reset()
                true
            }
        }
        val toolbarY = chipY + Flow.height(chipRects, chipY) + 4
        val toolbarH = DropGrid.toolbar(ctx, x, toolbarY, w, model) { scroll.reset() }

        val showRecent = h - (toolbarY + toolbarH - y) > 150
        val gridTop = toolbarY + toolbarH + 6
        val gridBottom = y + h - if (showRecent) RECENT_H + 4 else 0
        gridArea = Rect(x, gridTop, w, (gridBottom - gridTop).coerceAtLeast(0))
        DropGrid.grid(ctx, gridArea, model.items(filterCategory), scroll, appearAt)

        if (showRecent) renderRecent(ctx, Rect(x, y + h - RECENT_H, w, RECENT_H))
    }

    private fun priceColor(): Int = when (PriceStore.status) {
        is com.blazepack.alldrops.progress.PriceStatus.Failed -> RareTheme.orange
        else -> RareTheme.textDim
    }

    private fun renderRecent(ctx: PageContext, r: Rect) {
        val g = ctx.g
        val font = ctx.font
        Draw.panel(g, r.x, r.y, r.w, r.h, RareTheme.bgPanel, RareTheme.border)
        Draw.text(g, font, "Recent", r.x + 6, r.y + 4, RareTheme.textMuted)
        val tileW = 110
        val count = ((r.w - 12 + 6) / (tileW + 6)).coerceAtLeast(1)
        val recent = DropHistoryStore.recent(count)
        if (recent.isEmpty()) {
            Draw.text(g, font, "No drops logged yet — go play!", r.x + 6, r.y + 22, RareTheme.textDim)
            return
        }
        recent.forEachIndexed { i, hist ->
            val tx = r.x + 6 + i * (tileW + 6)
            val tileH = Motion.hover("recent:$i:${hist.id}", ctx.hovered(Rect(tx, r.y + 14, tileW, 28)))
            val ty = r.y + 14 - Math.round(tileH * 2f)
            val accent = RareTheme.categoryAccent(hist.category)
            if (tileH > 0f) Draw.rfill(g, tx - 2, ty - 2, tileW + 4, 32, RareTheme.withAlpha(accent and 0xFFFFFF, (30 * tileH).toInt()))
            Draw.panel(g, tx, ty, tileW, 28, Draw.lerpColor(RareTheme.bgRaised, RareTheme.bgHover, tileH), accent)
            ItemIcons.draw(g, hist.id, hist.category, tx + 4, ty + 6, 14)
            Draw.textFit(g, font, hist.name, tx + 22, ty + 4, tileW - 26, RareTheme.text)
            val live = PriceStore.get(hist.id)
            Draw.textFit(
                g, font,
                if (live > 0) PriceStore.format(live) else hist.rarity,
                tx + 22, ty + 15, tileW - 26,
                if (live > 0) RareTheme.gold else RareTheme.rarityColor(hist.rarity),
            )
            val tile = Rect(tx, r.y + 14, tileW, 28)
            if (ctx.hovered(tile)) {
                DropCatalog.get(hist.id)?.let { ctx.tooltip = DropGrid.tooltipFor(it) }
            }
            DropCatalog.get(hist.id)?.let { entry -> ctx.hits.add(tile) { b -> if (b == 0) { ctx.openDetail(entry, tile); true } else false } }
        }
    }

    override fun mouseScrolled(mx: Double, my: Double, amount: Double, bounds: Rect): Boolean {
        if (!gridArea.contains(mx, my)) return false
        scroll.wheel(amount)
        return true
    }

    override fun keyPressed(key: PageKey): Boolean = when (key) {
        PageKey.DOWN -> { scroll.scrollBy(DropGrid.CARD_H + DropGrid.GAP); true }
        PageKey.UP -> { scroll.scrollBy(-(DropGrid.CARD_H + DropGrid.GAP)); true }
        PageKey.PAGE_DOWN -> { scroll.page(1); true }
        PageKey.PAGE_UP -> { scroll.page(-1); true }
        PageKey.HOME -> { scroll.home(); true }
        PageKey.END -> { scroll.end(); true }
        else -> model.handleKey(key) { scroll.reset() }
    }
}
