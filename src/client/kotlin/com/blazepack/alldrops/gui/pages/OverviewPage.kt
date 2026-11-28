package com.blazepack.alldrops.gui.pages

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.gui.ItemIcons
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.input.MouseButtonEvent
import kotlin.math.ceil

class OverviewPage : RarePage {
    private var filterCategory: String? = null
    private var showMissingOnly = false
    private var sort = SortMode.NAME
    private var scroll = 0

    companion object {
        private const val CARD_W = 92
        private const val CARD_H = 78
        private const val RECENT_H = 48
        private const val TOP_H = 86
    }

    fun bindSection(section: NavSection) {
        if (section == NavSection.OVERVIEW) {
            filterCategory = null
        }
        scroll = 0
    }

    private fun filtered() = sort.sort(
        DropCatalog.all().filter { entry ->
            val catOk = filterCategory == null || entry.safeCategory == filterCategory
            val missOk = !showMissingOnly || !ProgressStore.isObtained(entry.safeId)
            catOk && missOk
        },
    )

    private fun contentHeight(cols: Int): Int {
        val rows = ceil(filtered().size / cols.toDouble()).toInt()
        return rows * (CARD_H + 6)
    }

    override fun render(
        g: GuiGraphicsExtractor,
        font: Font,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        mouseX: Int,
        mouseY: Int,
    ) {
        val totalAll = DropCatalog.entryCount().coerceAtLeast(1)
        val items = filtered()
        val scope = if (filterCategory == null) DropCatalog.all() else DropCatalog.entriesIn(filterCategory!!)
        val total = scope.size.coerceAtLeast(1)
        val got = scope.count { ProgressStore.isObtained(it.safeId) }
        val pct = got.toFloat() / total

        val ringBox = TOP_H
        Draw.glowPanel(g, x, y, ringBox, ringBox, RareTheme.bgPanel, RareTheme.purple)
        Draw.progressRing(g, x + ringBox / 2, y + ringBox / 2 - 4, 28, pct, RareTheme.border, RareTheme.purple, 4)
        Draw.centered(g, font, "${(pct * 1000).toInt() / 10.0}%", x + ringBox / 2, y + ringBox / 2 - 8, RareTheme.text)
        Draw.centered(g, font, "$got/$total", x + ringBox / 2, y + ringBox / 2 + 4, RareTheme.textMuted)

        val cardW = (w - ringBox - 16) / 3
        fun statCard(i: Int, title: String, value: String, accent: Int) {
            val cx = x + ringBox + 8 + i * (cardW + 4)
            Draw.panel(g, cx, y, cardW, 40, RareTheme.bgPanel, accent)
            Draw.text(g, font, title, cx + 8, y + 8, RareTheme.textMuted)
            Draw.text(g, font, value, cx + 8, y + 22, RareTheme.text)
        }
        statCard(0, "Rare drops logged", DropHistoryStore.all().size.toString(), RareTheme.gold)
        statCard(1, "Live drop value", PriceStore.format(PriceStore.totalHistoryValue()), RareTheme.cyan)
        statCard(2, "Collection value", PriceStore.format(PriceStore.totalObtainedValue()), RareTheme.green)

        val miniY = y + 48
        Draw.panel(g, x + ringBox + 8, miniY, cardW, 32, RareTheme.bgRaised, RareTheme.border)
        Draw.text(g, font, "Obtained", x + ringBox + 16, miniY + 6, RareTheme.textMuted)
        Draw.text(g, font, "$got", x + ringBox + 16, miniY + 17, RareTheme.green)
        Draw.panel(g, x + ringBox + 12 + cardW, miniY, cardW, 32, RareTheme.bgRaised, RareTheme.border)
        Draw.text(g, font, "Missing", x + ringBox + 20 + cardW, miniY + 6, RareTheme.textMuted)
        Draw.text(g, font, "${total - got}", x + ringBox + 20 + cardW, miniY + 17, RareTheme.orange)

        // Row 1: category chips
        var chipX = x
        val chipY = y + ringBox + 6
        drawChip(g, font, chipX, chipY, "All", filterCategory == null, mouseX, mouseY)
        chipX += font.width("All") + 14
        for (cat in DropCatalog.categories().sorted()) {
            val label = cat.replaceFirstChar { it.titlecase() }
            drawChip(g, font, chipX, chipY, label, filterCategory == cat, mouseX, mouseY, RareTheme.categoryAccent(cat))
            chipX += font.width(label) + 14
        }

        // Row 2: sort + missing
        var sortX = x
        val sortY = chipY + 16
        Draw.text(g, font, "Sort", sortX, sortY + 2, RareTheme.textDim)
        sortX += font.width("Sort") + 6
        for (mode in listOf(
            SortMode.NAME, SortMode.PRICE_HIGH, SortMode.PRICE_LOW,
            SortMode.COUNT_HIGH, SortMode.DATE_NEW, SortMode.MISSING_FIRST,
        )) {
            val label = mode.label
            val cw = font.width(label) + 8
            if (sortX + cw > x + w - 70) break
            drawChip(g, font, sortX, sortY, label, sort == mode, mouseX, mouseY)
            sortX += cw + 4
        }
        val missLabel = if (showMissingOnly) "Missing" else "All items"
        drawChip(g, font, x + w - font.width(missLabel) - 12, sortY, missLabel, showMissingOnly, mouseX, mouseY, RareTheme.orange)

        val showRecent = h > 220
        val recentBlock = if (showRecent) RECENT_H else 0
        val gridY = sortY + 16
        val gridH = (h - (gridY - y) - recentBlock).coerceAtLeast(40)
        val cols = ((w - 4) / (CARD_W + 6)).coerceAtLeast(1)
        val maxScroll = (contentHeight(cols) - gridH).coerceAtLeast(0)
        scroll = scroll.coerceIn(0, maxScroll)

        g.enableScissor(x, gridY, x + w, gridY + gridH)
        var col = 0
        var row = 0
        for (entry in items) {
            val cy = gridY + row * (CARD_H + 6) - scroll
            if (cy + CARD_H < gridY) {
                col++
                if (col >= cols) {
                    col = 0
                    row++
                }
                continue
            }
            if (cy > gridY + gridH) break
            val cx = x + col * (CARD_W + 6)
            val obtained = ProgressStore.isObtained(entry.safeId)
            val accent = RareTheme.categoryAccent(entry.safeCategory)
            Draw.panel(
                g, cx, cy, CARD_W, CARD_H,
                if (obtained) RareTheme.bgCard else RareTheme.bgCardDim,
                if (obtained) accent else RareTheme.border,
            )
            ItemIcons.draw(g, entry.safeId, entry.safeCategory, cx + CARD_W / 2 - 8, cy + 8, 16)
            Draw.centered(
                g, font, truncate(font, entry.safeName, CARD_W - 10),
                cx + CARD_W / 2, cy + 30,
                if (obtained) RareTheme.text else RareTheme.textDim,
            )
            val price = PriceStore.get(entry.safeId)
            Draw.centered(
                g, font,
                if (price > 0) PriceStore.format(price) else entry.safeCategory.replaceFirstChar { it.titlecase() },
                cx + CARD_W / 2, cy + 42,
                if (price > 0) RareTheme.gold else if (obtained) accent else RareTheme.textDim,
            )
            if (obtained) {
                val count = ProgressStore.get(entry.safeId)?.count ?: 1
                Draw.panel(g, cx + 14, cy + CARD_H - 16, CARD_W - 28, 11, RareTheme.withAlpha(0x5CFF9A, 40), RareTheme.green)
                Draw.centered(g, font, "Got: ${count}x", cx + CARD_W / 2, cy + CARD_H - 14, RareTheme.green)
            } else {
                Draw.centered(g, font, "Missing", cx + CARD_W / 2, cy + CARD_H - 14, RareTheme.textDim)
            }
            col++
            if (col >= cols) {
                col = 0
                row++
            }
        }
        g.disableScissor()

        if (showRecent) {
            val recentY = y + h - 36
            Draw.panel(g, x, recentY - 12, w, RECENT_H, RareTheme.bgPanel, RareTheme.border)
            Draw.text(g, font, "Recent", x + 6, recentY - 8, RareTheme.textMuted)
            var rx = x + 6
            for (hist in DropHistoryStore.recent(4)) {
                Draw.panel(g, rx, recentY + 4, 110, 28, RareTheme.bgRaised, RareTheme.categoryAccent(hist.category))
                ItemIcons.draw(g, hist.id, hist.category, rx + 4, recentY + 10, 14)
                Draw.text(g, font, truncate(font, hist.name, 86), rx + 22, recentY + 8, RareTheme.text)
                val live = PriceStore.get(hist.id)
                Draw.text(
                    g, font,
                    if (live > 0) PriceStore.format(live) else hist.rarity,
                    rx + 22, recentY + 18,
                    if (live > 0) RareTheme.gold else RareTheme.rarityColor(hist.rarity),
                )
                rx += 116
                if (rx > x + w - 110) break
            }
        }
    }

    private fun drawChip(
        g: GuiGraphicsExtractor,
        font: Font,
        x: Int,
        y: Int,
        label: String,
        active: Boolean,
        mx: Int,
        my: Int,
        accent: Int = RareTheme.purple,
    ) {
        val w = font.width(label) + 10
        val hovered = Draw.hit(mx.toDouble(), my.toDouble(), x, y, w, 14)
        val fill = when {
            active -> RareTheme.withAlpha(accent and 0xFFFFFF, 60)
            hovered -> RareTheme.bgHover
            else -> RareTheme.bgRaised
        }
        Draw.panel(g, x, y, w, 14, fill, if (active) accent else RareTheme.border)
        Draw.text(g, font, label, x + 5, y + 3, if (active) RareTheme.text else RareTheme.textMuted)
    }

    fun onChipClick(font: Font, contentX: Int, contentY: Int, contentW: Int, mx: Double, my: Double): Boolean {
        // Category row
        var chipX = contentX
        val chipY = contentY + TOP_H + 6
        fun tryChip(label: String, action: () -> Unit): Boolean {
            val w = font.width(label) + 10
            if (Draw.hit(mx, my, chipX, chipY, w, 14)) {
                action()
                scroll = 0
                return true
            }
            chipX += w + 4
            return false
        }
        if (tryChip("All") { filterCategory = null }) return true
        for (cat in DropCatalog.categories().sorted()) {
            val label = cat.replaceFirstChar { it.titlecase() }
            if (tryChip(label) { filterCategory = cat }) return true
        }

        // Sort row
        var sortX = contentX + font.width("Sort") + 6
        val sortY = chipY + 16
        for (mode in listOf(
            SortMode.NAME, SortMode.PRICE_HIGH, SortMode.PRICE_LOW,
            SortMode.COUNT_HIGH, SortMode.DATE_NEW, SortMode.MISSING_FIRST,
        )) {
            val label = mode.label
            val cw = font.width(label) + 8
            if (sortX + cw > contentX + contentW - 70) break
            if (Draw.hit(mx, my, sortX, sortY, cw, 14)) {
                sort = mode
                scroll = 0
                return true
            }
            sortX += cw + 4
        }
        val missLabel = if (showMissingOnly) "Missing" else "All items"
        val mw = font.width(missLabel) + 10
        if (Draw.hit(mx, my, contentX + contentW - mw - 2, sortY, mw, 14)) {
            showMissingOnly = !showMissingOnly
            scroll = 0
            return true
        }
        return false
    }

    override fun mouseClicked(event: MouseButtonEvent, x: Int, y: Int, w: Int, h: Int): Boolean = false

    override fun mouseScrolled(mx: Double, my: Double, sx: Double, sy: Double, x: Int, y: Int, w: Int, h: Int): Boolean {
        val showRecent = h > 220
        val recentBlock = if (showRecent) RECENT_H else 0
        val gridY = y + TOP_H + 6 + 16 + 16
        val gridH = (h - (gridY - y) - recentBlock).coerceAtLeast(40)
        if (!Draw.hit(mx, my, x, gridY, w, gridH)) return false
        val cols = ((w - 4) / (CARD_W + 6)).coerceAtLeast(1)
        val maxScroll = (contentHeight(cols) - gridH).coerceAtLeast(0)
        scroll = (scroll - (sy * 18).toInt()).coerceIn(0, maxScroll)
        return true
    }

    private fun truncate(font: Font, s: String, maxW: Int): String {
        if (font.width(s) <= maxW) return s
        var cut = s
        while (cut.isNotEmpty() && font.width("$cut…") > maxW) cut = cut.dropLast(1)
        return "$cut…"
    }
}
