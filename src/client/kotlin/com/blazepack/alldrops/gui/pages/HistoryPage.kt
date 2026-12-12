package com.blazepack.alldrops.gui.pages

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.core.Rarity
import com.blazepack.alldrops.gui.DropGrid
import com.blazepack.alldrops.gui.ItemIcons
import com.blazepack.alldrops.gui.layout.Flow
import com.blazepack.alldrops.gui.layout.Rect
import com.blazepack.alldrops.gui.layout.ScrollState
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.Motion
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.HistoryEntry
import com.blazepack.alldrops.progress.ProgressStore
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class HistoryPage : RarePage {
    private var rarityFilter: Rarity? = null
    private val rowH = 18
    private var pendingDelete: HistoryEntry? = null
    private var pendingDeleteAt = 0L
    private val scroll = ScrollState(step = rowH)
    private var listArea = Rect(0, 0, 0, 0)
    private val dateFmt = DateTimeFormatter.ofPattern("MMM d yyyy").withZone(ZoneId.systemDefault())

    private fun filtered(all: List<HistoryEntry>): List<HistoryEntry> {
        val f = rarityFilter ?: return all
        return all.filter { Rarity.parse(it.rarity) == f }
    }

    override fun render(ctx: PageContext) {
        val g = ctx.g
        val font = ctx.font
        val (x, y, w, h) = ctx.bounds
        val all = DropHistoryStore.all()
        val list = filtered(all)

        Draw.text(g, font, "Drop History", x, y, RareTheme.gold)
        Draw.text(g, font, "${list.size} events", x + font.width("Drop History") + 10, y, RareTheme.textMuted)

        // Filter chips come from the rarities actually logged (the old fixed list offered
        // Mythic / Divine, which no catalog drop has, and hid Rare / Uncommon).
        val rarities = all.map { Rarity.parse(it.rarity) }.distinct().sortedDescending()
        val options = listOf<Rarity?>(null) + rarities
        val labels = options.map { it?.label ?: "All" }
        val rects = Flow.layout(labels.map { font.width(it) + 10 }, x, y + 14, w, 14)
        options.forEachIndexed { i, r ->
            DropGrid.chip(ctx, rects[i], labels[i], rarityFilter == r, r?.let { RareTheme.rarityColor(it.name) } ?: RareTheme.purple)
            ctx.hits.add(rects[i]) { _ ->
                rarityFilter = r
                scroll.reset()
                true
            }
        }

        // Column layout: item gets the most room; narrow windows drop the source column.
        val tableY = y + 14 + Flow.height(rects, y + 14) + 6
        val showSource = w >= 300
        val dateW = font.width("Mmm 00 0000") + 6
        val rarityW = font.width("Legendary") + 8
        val sourceW = if (showSource) (w / 4).coerceAtLeast(60) else 0
        val itemW = w - 22 - rarityW - sourceW - dateW
        val rarityX = x + 22 + itemW
        val sourceX = rarityX + rarityW
        val dateX = x + w - dateW

        Draw.panel(g, x, tableY, w, 14, RareTheme.bgRaised, RareTheme.border)
        Draw.text(g, font, "Item", x + 22, tableY + 3, RareTheme.textMuted)
        Draw.text(g, font, "Rarity", rarityX, tableY + 3, RareTheme.textMuted)
        if (showSource) Draw.text(g, font, "Source", sourceX, tableY + 3, RareTheme.textMuted)
        Draw.text(g, font, "Date", dateX, tableY + 3, RareTheme.textMuted)

        listArea = Rect(x, tableY + 16, w, (y + h - tableY - 16).coerceAtLeast(0))
        scroll.update(list.size * rowH, listArea.h)

        if (list.isEmpty()) {
            Draw.centered(g, font, "No drops logged yet — go play!", x + w / 2, listArea.y + 20, RareTheme.textMuted)
            return
        }

        val first = scroll.offset / rowH
        val last = ((scroll.offset + listArea.h) / rowH).coerceAtMost(list.size - 1)
        g.enableScissor(listArea.x, listArea.y, listArea.right, listArea.bottom)
        for (i in first..last) {
            val e = list[i]
            val ry = listArea.y + i * rowH - scroll.offset
            val row = Rect(x, ry, w, rowH - 1)
            val hovered = ctx.hovered(row, listArea)
            val hv = Motion.hover("history:${e.at}:${e.id}", hovered)
            val base = if (i % 2 == 0) RareTheme.bgPanel else RareTheme.bgRaised
            val rarityColor = RareTheme.rarityColor(e.rarity)
            Draw.panel(g, x, ry, w, rowH - 1, Draw.lerpColor(base, RareTheme.bgHover, hv), Draw.lerpColor(RareTheme.border, rarityColor, hv * 0.7f))
            // Rarity bar grows in from the left edge, and the row's content nudges right, on hover.
            if (hv > 0f) g.fill(x + 1, ry + 2, x + 1 + Math.round(hv * 2f), ry + rowH - 3, rarityColor)
            val nudge = Math.round(hv * 2f)
            ItemIcons.draw(g, e.id, e.category, x + 3 + nudge, ry + 1, 14)
            Draw.textFit(g, font, e.name, x + 22 + nudge, ry + 5, itemW - 4, RareTheme.text)
            Draw.textFit(g, font, Rarity.parse(e.rarity).label, rarityX, ry + 5, rarityW - 4, RareTheme.rarityColor(e.rarity))
            // Rows from before source tracking stored a guess from the catalog; don't present it as fact.
            val sourceText = if (e.sourceKey.isEmpty()) "Unknown (older entry)" else e.source
            if (showSource) Draw.textFit(g, font, sourceText, sourceX, ry + 5, sourceW - 4, if (e.sourceKey.isEmpty()) RareTheme.textDim else RareTheme.textMuted)
            Draw.text(g, font, formatDate(e.at), dateX, ry + 5, RareTheme.textDim)
            val armed = pendingDelete == e && System.currentTimeMillis() - pendingDeleteAt < 3_000
            if (armed) {
                Draw.panel(g, x, ry, w, rowH - 1, RareTheme.withAlpha(0xFF6B7A, 40), RareTheme.red)
                Draw.textFit(g, font, "Right-click again to delete this record (also takes 1 off its count)", x + 22, ry + 5, w - 30, RareTheme.red)
            }
            if (hovered) ctx.tooltip = (DropCatalog.get(e.id)?.let { DropGrid.tooltipFor(it) } ?: emptyList()) +
                listOf("Right-click twice to delete this record" to RareTheme.textDim)
            ctx.hits.add(row, listArea) { b ->
                when (b) {
                    0 -> DropCatalog.get(e.id)?.let { entry -> ctx.openDetail(entry, row); true } ?: false
                    1 -> {
                        if (armed) {
                            if (DropHistoryStore.remove(e)) ProgressStore.removeOne(e.id)
                            pendingDelete = null
                        } else {
                            pendingDelete = e
                            pendingDeleteAt = System.currentTimeMillis()
                        }
                        true
                    }
                    else -> false
                }
            }
        }
        g.disableScissor()
        DropGrid.scrollbar(ctx, listArea, scroll)
    }

    override fun mouseScrolled(mx: Double, my: Double, amount: Double, bounds: Rect): Boolean {
        if (!listArea.contains(mx, my)) return false
        scroll.wheel(amount)
        return true
    }

    override fun keyPressed(key: PageKey): Boolean = when (key) {
        PageKey.DOWN -> { scroll.scrollBy(rowH); true }
        PageKey.UP -> { scroll.scrollBy(-rowH); true }
        PageKey.PAGE_DOWN -> { scroll.page(1); true }
        PageKey.PAGE_UP -> { scroll.page(-1); true }
        PageKey.HOME -> { scroll.home(); true }
        PageKey.END -> { scroll.end(); true }
        else -> false
    }

    private fun formatDate(at: Long): String = if (at <= 0L) "-" else dateFmt.format(Instant.ofEpochMilli(at))
}
