package com.blazepack.alldrops.gui.pages

import com.blazepack.alldrops.gui.ItemIcons
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.HistoryEntry
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class HistoryPage : RarePage {
    private var rarityFilter: String? = null
    private var scroll = 0
    private val rowH = 18

    private fun filtered(): List<HistoryEntry> {
        val all = DropHistoryStore.all()
        return if (rarityFilter == null) all else all.filter { it.rarity.equals(rarityFilter, true) }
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
        Draw.text(g, font, "Drop History", x, y, RareTheme.gold)
        Draw.text(g, font, "${filtered().size} events", x + font.width("Drop History") + 10, y, RareTheme.textMuted)

        // Rarity filters
        var fx = x
        val fy = y + 14
        for (r in listOf(null to "All", "LEGENDARY" to "Legendary", "MYTHIC" to "Mythic", "EPIC" to "Epic", "DIVINE" to "Divine")) {
            val active = rarityFilter == r.first
            val label = r.second
            val fw = font.width(label) + 10
            Draw.panel(
                g, fx, fy, fw, 14,
                if (active) RareTheme.withAlpha(0xA875FF, 70) else RareTheme.bgRaised,
                if (active) RareTheme.purple else RareTheme.border,
            )
            Draw.text(g, font, label, fx + 5, fy + 3, if (active) RareTheme.text else RareTheme.textMuted)
            fx += fw + 4
        }

        // Table header
        val tableY = fy + 20
        Draw.panel(g, x, tableY, w, 14, RareTheme.bgRaised, RareTheme.border)
        Draw.text(g, font, "Item", x + 22, tableY + 3, RareTheme.textMuted)
        Draw.text(g, font, "Rarity", x + w / 3, tableY + 3, RareTheme.textMuted)
        Draw.text(g, font, "Source", x + w / 2, tableY + 3, RareTheme.textMuted)
        Draw.text(g, font, "Date", x + w * 3 / 4, tableY + 3, RareTheme.textMuted)

        val list = filtered()
        val startY = tableY + 16
        val visible = ((h - (startY - y) - 4) / rowH).coerceAtLeast(1)
        val maxScroll = (list.size - visible).coerceAtLeast(0)
        scroll = scroll.coerceIn(0, maxScroll)

        var row = 0
        for (i in scroll until (scroll + visible).coerceAtMost(list.size)) {
            val e = list[i]
            val ry = startY + row * rowH
            val bg = if (row % 2 == 0) RareTheme.bgPanel else RareTheme.bgRaised
            Draw.panel(g, x, ry, w, rowH - 1, bg, RareTheme.border)
            g.item(ItemIcons.forEntry(e.category, e.id), x + 3, ry + 1)
            Draw.text(g, font, e.name.take(28), x + 22, ry + 5, RareTheme.text)
            Draw.text(g, font, e.rarity, x + w / 3, ry + 5, RareTheme.rarityColor(e.rarity))
            Draw.text(g, font, e.source.take(22), x + w / 2, ry + 5, RareTheme.textMuted)
            Draw.text(g, font, formatDate(e.at), x + w * 3 / 4, ry + 5, RareTheme.textDim)
            row++
        }

        if (list.isEmpty()) {
            Draw.centered(g, font, "No drops logged yet — go play!", x + w / 2, startY + 20, RareTheme.textMuted)
        }
    }

    fun onFilterClick(font: Font, x: Int, y: Int, mx: Double, my: Double): Boolean {
        var fx = x
        val fy = y + 14
        for (r in listOf(null to "All", "LEGENDARY" to "Legendary", "MYTHIC" to "Mythic", "EPIC" to "Epic", "DIVINE" to "Divine")) {
            val fw = font.width(r.second) + 10
            if (Draw.hit(mx, my, fx, fy, fw, 14)) {
                rarityFilter = r.first
                scroll = 0
                return true
            }
            fx += fw + 4
        }
        return false
    }

    override fun mouseScrolled(mx: Double, my: Double, sx: Double, sy: Double, x: Int, y: Int, w: Int, h: Int): Boolean {
        scroll = (scroll - sy.toInt()).coerceAtLeast(0)
        return true
    }

    private fun formatDate(at: Long): String {
        if (at <= 0L) return "-"
        val fmt = DateTimeFormatter.ofPattern("MMM d yyyy").withZone(ZoneId.systemDefault())
        return fmt.format(Instant.ofEpochMilli(at))
    }
}
