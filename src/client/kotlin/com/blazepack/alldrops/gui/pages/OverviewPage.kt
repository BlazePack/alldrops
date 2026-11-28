package com.blazepack.alldrops.gui.pages

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.gui.ItemIcons
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.ProgressStore
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.input.MouseButtonEvent
import kotlin.math.ceil

class OverviewPage : RarePage {
    private var filterCategory: String? = null
    private var showMissingOnly = false
    private var scroll = 0
    private val maxScroll get() = (ceil(filtered().size / 4.0).toInt() * (CARD_H + 6) - 120).coerceAtLeast(0)

    companion object {
        private const val CARD_W = 92
        private const val CARD_H = 78
    }

    private fun filtered() = DropCatalog.all().filter { entry ->
        val catOk = filterCategory == null || entry.safeCategory == filterCategory
        val missOk = !showMissingOnly || !ProgressStore.isObtained(entry.safeId)
        catOk && missOk
    }.sortedBy { it.safeName }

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
        val total = DropCatalog.entryCount().coerceAtLeast(1)
        val got = ProgressStore.obtainedCount()
        val pct = got.toFloat() / total

        // Top progress + stats row
        val ringBox = 86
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
        statCard(1, "Est. drop value", formatCoins(DropHistoryStore.totalEstimatedValue()), RareTheme.cyan)
        statCard(2, "Categories", DropCatalog.categoryCount().toString(), RareTheme.green)

        // Mini rings for obtained vs missing
        val miniY = y + 48
        Draw.panel(g, x + ringBox + 8, miniY, cardW, 32, RareTheme.bgRaised, RareTheme.border)
        Draw.text(g, font, "Obtained", x + ringBox + 16, miniY + 6, RareTheme.textMuted)
        Draw.text(g, font, "$got", x + ringBox + 16, miniY + 17, RareTheme.green)
        Draw.panel(g, x + ringBox + 12 + cardW, miniY, cardW, 32, RareTheme.bgRaised, RareTheme.border)
        Draw.text(g, font, "Missing", x + ringBox + 20 + cardW, miniY + 6, RareTheme.textMuted)
        Draw.text(g, font, "${total - got}", x + ringBox + 20 + cardW, miniY + 17, RareTheme.orange)

        // Category chips
        var chipX = x
        val chipY = y + ringBox + 8
        drawChip(g, font, chipX, chipY, "All", filterCategory == null, mouseX, mouseY)
        chipX += font.width("All") + 14
        for (cat in DropCatalog.categories().sorted()) {
            val label = cat.replaceFirstChar { it.titlecase() }
            drawChip(g, font, chipX, chipY, label, filterCategory == cat, mouseX, mouseY, RareTheme.categoryAccent(cat))
            chipX += font.width(label) + 14
        }
        val missLabel = if (showMissingOnly) "Missing only" else "Show all"
        drawChip(g, font, chipX + 8, chipY, missLabel, showMissingOnly, mouseX, mouseY, RareTheme.orange)

        // Item card grid
        val gridY = chipY + 18
        val gridH = h - (gridY - y)
        val cols = ((w - 4) / (CARD_W + 6)).coerceAtLeast(1)
        val items = filtered()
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
            val fill = if (obtained) RareTheme.bgCard else RareTheme.bgCardDim
            val border = if (obtained) accent else RareTheme.border
            Draw.panel(g, cx, cy, CARD_W, CARD_H, fill, border)

            g.item(ItemIcons.forEntry(entry.safeCategory, entry.safeId), cx + CARD_W / 2 - 8, cy + 10)

            val nameColor = if (obtained) RareTheme.text else RareTheme.textDim
            val name = truncate(font, entry.safeName, CARD_W - 10)
            Draw.centered(g, font, name, cx + CARD_W / 2, cy + 32, nameColor)
            Draw.centered(
                g,
                font,
                entry.safeCategory.replaceFirstChar { it.titlecase() },
                cx + CARD_W / 2,
                cy + 44,
                if (obtained) accent else RareTheme.textDim,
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

        // Recent drops strip at bottom of overview when space — skip if tight
        if (h > 220) {
            val recentY = y + h - 36
            Draw.text(g, font, "Recent", x, recentY - 10, RareTheme.textMuted)
            var rx = x
            for (hist in DropHistoryStore.recent(4)) {
                Draw.panel(g, rx, recentY, 110, 28, RareTheme.bgRaised, RareTheme.categoryAccent(hist.category))
                Draw.text(g, font, truncate(font, hist.name, 100), rx + 5, recentY + 6, RareTheme.text)
                Draw.text(g, font, hist.rarity, rx + 5, recentY + 16, RareTheme.rarityColor(hist.rarity))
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

    override fun mouseClicked(event: MouseButtonEvent, x: Int, y: Int, w: Int, h: Int): Boolean {
        if (event.button() != 0) return false
        val chipY = y + 86 + 8
        var chipX = x
        // All
        val allW = 10 + 3 // approx handled below
        fun chip(label: String, action: () -> Unit): Boolean {
            val cw = label.length * 6 + 14 // rough; use font later if needed
            // Better: recompute with same layout as render — use fixed widths from labels
            return false
        }
        // Recreate chip hitboxes precisely
        val fontWidthApprox: (String) -> Int = { it.length * 6 + 4 } // fallback; Screen passes real clicks via RareTrackScreen with font

        // Handled in RareTrackScreen with font access via onChipClick
        return false
    }

    fun onChipClick(font: Font, contentX: Int, contentY: Int, mx: Double, my: Double): Boolean {
        val chipY = contentY + 86 + 8
        var chipX = contentX
        fun tryChip(label: String, action: () -> Unit): Boolean {
            val w = font.width(label) + 10
            if (Draw.hit(mx, my, chipX, chipY, w, 14)) {
                action()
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
        chipX += 8
        val missLabel = if (showMissingOnly) "Missing only" else "Show all"
        if (tryChip(missLabel) { showMissingOnly = !showMissingOnly }) return true
        return false
    }

    override fun mouseScrolled(mx: Double, my: Double, sx: Double, sy: Double, x: Int, y: Int, w: Int, h: Int): Boolean {
        scroll = (scroll - (sy * 16).toInt()).coerceIn(0, maxScroll)
        return true
    }

    private fun truncate(font: Font, s: String, maxW: Int): String {
        if (font.width(s) <= maxW) return s
        var cut = s
        while (cut.isNotEmpty() && font.width("$cut…") > maxW) cut = cut.dropLast(1)
        return "$cut…"
    }

    private fun formatCoins(v: Double): String = when {
        v >= 1_000_000_000 -> "${"%.1f".format(v / 1_000_000_000)}b"
        v >= 1_000_000 -> "${"%.1f".format(v / 1_000_000)}m"
        v >= 1_000 -> "${"%.1f".format(v / 1_000)}k"
        else -> v.toInt().toString()
    }
}
