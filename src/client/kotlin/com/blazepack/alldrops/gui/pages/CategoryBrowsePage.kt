package com.blazepack.alldrops.gui.pages

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.catalog.DropEntry
import com.blazepack.alldrops.gui.ItemIcons
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.input.MouseButtonEvent
import kotlin.math.ceil

/**
 * Category hub → subgroup cards → drop grid with sort.
 * Used for Slayers, Dungeons, Dyes, Farming, Fishing, Mining, Diana, Misc.
 */
class CategoryBrowsePage : RarePage {
    private var category: String = "slayers"
    private var title: String = "Slayers"
    private var subgroup: String? = null
    private var sort = SortMode.NAME
    private var scroll = 0
    private var showMissingOnly = false

    companion object {
        private const val CARD_W = 92
        private const val CARD_H = 78
        private const val HUB_CARD_H = 70
    }

    fun bind(category: String, title: String) {
        if (this.category != category) {
            this.category = category
            this.title = title
            subgroup = null
            scroll = 0
            sort = SortMode.NAME
            showMissingOnly = false
        } else {
            this.title = title
        }
    }

    fun resetToHub() {
        subgroup = null
        scroll = 0
    }

    private fun hubGroups(): List<String> = DropCatalog.subgroups(category)

    private fun drops(): List<DropEntry> {
        val base = if (subgroup == null) {
            DropCatalog.entriesIn(category)
        } else {
            DropCatalog.entriesInSubgroup(category, subgroup!!)
        }
        val filtered = if (showMissingOnly) base.filter { !ProgressStore.isObtained(it.safeId) } else base
        return sort.sort(filtered)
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
        if (subgroup == null) {
            renderHub(g, font, x, y, w, h, mouseX, mouseY)
        } else {
            renderGrid(g, font, x, y, w, h, mouseX, mouseY)
        }
    }

    private fun renderHub(
        g: GuiGraphicsExtractor,
        font: Font,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        mouseX: Int,
        mouseY: Int,
    ) {
        Draw.text(g, font, title, x, y, RareTheme.gold)
        Draw.text(g, font, "Choose a group", x + font.width(title) + 8, y, RareTheme.textMuted)

        val groups = hubGroups()
        val total = DropCatalog.entriesIn(category).size
        val got = DropCatalog.entriesIn(category).count { ProgressStore.isObtained(it.safeId) }
        Draw.text(g, font, "$got / $total collected", x, y + 12, RareTheme.textDim)

        val cardW = (w - 8) / 2
        val startY = y + 28
        val cols = 2
        val contentH = ceil(groups.size / cols.toDouble()).toInt() * (HUB_CARD_H + 8)
        val viewH = h - 28
        val maxScroll = (contentH - viewH).coerceAtLeast(0)
        scroll = scroll.coerceIn(0, maxScroll)

        g.enableScissor(x, startY, x + w, y + h)
        groups.forEachIndexed { i, name ->
            val col = i % cols
            val row = i / cols
            val cx = x + col * (cardW + 8)
            val cy = startY + row * (HUB_CARD_H + 8) - scroll
            if (cy + HUB_CARD_H < startY || cy > y + h) return@forEachIndexed

            val entries = DropCatalog.entriesInSubgroup(category, name)
            val gGot = entries.count { ProgressStore.isObtained(it.safeId) }
            val pct = if (entries.isEmpty()) 0f else gGot.toFloat() / entries.size
            val accent = RareTheme.categoryAccent(category)
            val hovered = Draw.hit(mouseX.toDouble(), mouseY.toDouble(), cx, cy, cardW, HUB_CARD_H)

            Draw.glowPanel(g, cx, cy, cardW, HUB_CARD_H, if (hovered) RareTheme.bgHover else RareTheme.bgPanel, accent)
            Draw.text(g, font, truncate(font, name, cardW - 50), cx + 10, cy + 10, RareTheme.text)
            Draw.text(g, font, "$gGot / ${entries.size} items", cx + 10, cy + 24, RareTheme.textMuted)
            Draw.bar(g, cx + 10, cy + 42, cardW - 20, 10, pct, RareTheme.withAlpha(accent and 0xFFFFFF, 200))
            Draw.centered(g, font, "${(pct * 100).toInt()}%", cx + cardW - 22, cy + 10, accent)
            Draw.text(g, font, "Open →", cx + 10, cy + 56, RareTheme.cyan)

            // Preview icons
            var ix = cx + cardW - 58
            for (entry in entries.take(3)) {
                ItemIcons.draw(g, entry.safeId, entry.safeCategory, ix, cy + 50, 12)
                ix += 14
            }
        }
        g.disableScissor()
    }

    private fun renderGrid(
        g: GuiGraphicsExtractor,
        font: Font,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        mouseX: Int,
        mouseY: Int,
    ) {
        // Back + title
        val backW = font.width("← Back") + 10
        Draw.panel(g, x, y, backW, 14, RareTheme.bgRaised, RareTheme.border)
        Draw.text(g, font, "← Back", x + 5, y + 3, RareTheme.cyan)
        Draw.text(g, font, subgroup ?: title, x + backW + 8, y + 3, RareTheme.gold)

        val items = drops()
        val got = items.count { ProgressStore.isObtained(it.safeId) }
        Draw.text(g, font, "$got/${items.size}", x + w - font.width("$got/${items.size}"), y + 3, RareTheme.textMuted)

        // Sort chips
        var chipX = x
        val chipY = y + 18
        for (mode in SortMode.entries) {
            val label = mode.label
            val cw = font.width(label) + 8
            if (chipX + cw > x + w - 80) break
            val active = sort == mode
            Draw.panel(
                g, chipX, chipY, cw, 12,
                if (active) RareTheme.withAlpha(0xA875FF, 70) else RareTheme.bgRaised,
                if (active) RareTheme.purple else RareTheme.border,
            )
            Draw.text(g, font, label, chipX + 4, chipY + 2, if (active) RareTheme.text else RareTheme.textMuted)
            chipX += cw + 3
        }
        val missLabel = if (showMissingOnly) "Missing" else "All"
        val mw = font.width(missLabel) + 8
        Draw.panel(
            g, x + w - mw, chipY, mw, 12,
            if (showMissingOnly) RareTheme.withAlpha(0xFF9B4A, 70) else RareTheme.bgRaised,
            if (showMissingOnly) RareTheme.orange else RareTheme.border,
        )
        Draw.text(g, font, missLabel, x + w - mw + 4, chipY + 2, RareTheme.text)

        val gridY = chipY + 16
        val gridH = (h - (gridY - y)).coerceAtLeast(40)
        val cols = ((w - 4) / (CARD_W + 6)).coerceAtLeast(1)
        val contentH = ceil(items.size / cols.toDouble()).toInt() * (CARD_H + 6)
        val maxScroll = (contentH - gridH).coerceAtLeast(0)
        scroll = scroll.coerceIn(0, maxScroll)

        g.enableScissor(x, gridY, x + w, gridY + gridH)
        var col = 0
        var row = 0
        for (entry in items) {
            val cy = gridY + row * (CARD_H + 6) - scroll
            if (cy + CARD_H >= gridY && cy <= gridY + gridH) {
                drawItemCard(g, font, entry, x + col * (CARD_W + 6), cy)
            }
            col++
            if (col >= cols) {
                col = 0
                row++
            }
        }
        g.disableScissor()
    }

    private fun drawItemCard(g: GuiGraphicsExtractor, font: Font, entry: DropEntry, cx: Int, cy: Int) {
        val obtained = ProgressStore.isObtained(entry.safeId)
        val accent = RareTheme.categoryAccent(entry.safeCategory)
        Draw.panel(
            g, cx, cy, CARD_W, CARD_H,
            if (obtained) RareTheme.bgCard else RareTheme.bgCardDim,
            if (obtained) accent else RareTheme.border,
        )
        ItemIcons.draw(g, entry.safeId, entry.safeCategory, cx + CARD_W / 2 - 8, cy + 8, 16)
        Draw.centered(g, font, truncate(font, entry.safeName, CARD_W - 10), cx + CARD_W / 2, cy + 30,
            if (obtained) RareTheme.text else RareTheme.textDim)
        val price = PriceStore.get(entry.safeId)
        Draw.centered(
            g, font,
            if (price > 0) PriceStore.format(price) else entry.safeRarity.replaceFirstChar { it.titlecase() },
            cx + CARD_W / 2, cy + 42,
            if (price > 0) RareTheme.gold else RareTheme.rarityColor(entry.safeRarity),
        )
        if (obtained) {
            val count = ProgressStore.get(entry.safeId)?.count ?: 1
            Draw.panel(g, cx + 14, cy + CARD_H - 16, CARD_W - 28, 11, RareTheme.withAlpha(0x5CFF9A, 40), RareTheme.green)
            Draw.centered(g, font, "Got: ${count}x", cx + CARD_W / 2, cy + CARD_H - 14, RareTheme.green)
        } else {
            Draw.centered(g, font, "Missing", cx + CARD_W / 2, cy + CARD_H - 14, RareTheme.textDim)
        }
    }

    fun onClick(font: Font, x: Int, y: Int, w: Int, h: Int, event: MouseButtonEvent): Boolean {
        if (event.button() != 0) return false
        val mx = event.x()
        val my = event.y()

        if (subgroup != null) {
            val backW = font.width("← Back") + 10
            if (Draw.hit(mx, my, x, y, backW, 14)) {
                subgroup = null
                scroll = 0
                return true
            }
            // Sort chips
            var chipX = x
            val chipY = y + 18
            for (mode in SortMode.entries) {
                val label = mode.label
                val cw = font.width(label) + 8
                if (chipX + cw > x + w - 80) break
                if (Draw.hit(mx, my, chipX, chipY, cw, 12)) {
                    sort = mode
                    scroll = 0
                    return true
                }
                chipX += cw + 3
            }
            val missLabel = if (showMissingOnly) "Missing" else "All"
            val mw = font.width(missLabel) + 8
            if (Draw.hit(mx, my, x + w - mw, chipY, mw, 12)) {
                showMissingOnly = !showMissingOnly
                scroll = 0
                return true
            }
            return false
        }

        // Hub card clicks
        val groups = hubGroups()
        val cardW = (w - 8) / 2
        val startY = y + 28
        groups.forEachIndexed { i, name ->
            val col = i % 2
            val row = i / 2
            val cx = x + col * (cardW + 8)
            val cy = startY + row * (HUB_CARD_H + 8) - scroll
            if (Draw.hit(mx, my, cx, cy, cardW, HUB_CARD_H)) {
                subgroup = name
                scroll = 0
                return true
            }
        }
        return false
    }

    override fun mouseScrolled(mx: Double, my: Double, sx: Double, sy: Double, x: Int, y: Int, w: Int, h: Int): Boolean {
        scroll = (scroll - (sy * 18).toInt()).coerceAtLeast(0)
        return true
    }

    private fun truncate(font: Font, s: String, maxW: Int): String {
        if (font.width(s) <= maxW) return s
        var cut = s
        while (cut.isNotEmpty() && font.width("$cut…") > maxW) cut = cut.dropLast(1)
        return "$cut…"
    }
}
