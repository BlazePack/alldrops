package com.blazepack.alldrops.gui.pages

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.ProgressStore
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor

class StatsPage : RarePage {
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
        Draw.text(g, font, "Statistics", x, y, RareTheme.gold)

        val history = DropHistoryStore.all()
        val totalValue = DropHistoryStore.totalEstimatedValue()
        val avg = if (history.isEmpty()) 0.0 else totalValue / history.size

        val cards = listOf(
            Triple("Total drop value", format(totalValue), RareTheme.gold),
            Triple("Drops logged", history.size.toString(), RareTheme.purple),
            Triple("Avg value / drop", format(avg), RareTheme.cyan),
            Triple("Collection %", "${ProgressStore.obtainedCount()}/${DropCatalog.entryCount()}", RareTheme.green),
        )
        val cw = (w - 12) / 2
        cards.forEachIndexed { i, (title, value, accent) ->
            val cx = x + (i % 2) * (cw + 12)
            val cy = y + 16 + (i / 2) * 42
            Draw.panel(g, cx, cy, cw, 36, RareTheme.bgPanel, accent)
            Draw.text(g, font, title, cx + 10, cy + 8, RareTheme.textMuted)
            Draw.text(g, font, value, cx + 10, cy + 20, RareTheme.text)
        }

        // Distribution by category
        val distY = y + 110
        Draw.text(g, font, "Drop distribution (history)", x, distY, RareTheme.textMuted)
        val byCat = history.groupingBy { it.category.ifBlank { "misc" } }.eachCount()
        val max = byCat.values.maxOrNull()?.coerceAtLeast(1) ?: 1
        var barY = distY + 14
        for ((cat, count) in byCat.entries.sortedByDescending { it.value }) {
            val accent = RareTheme.categoryAccent(cat)
            val barW = ((w - 80) * count.toFloat() / max).toInt().coerceAtLeast(4)
            Draw.text(g, font, cat.replaceFirstChar { it.titlecase() }, x, barY, RareTheme.textMuted)
            Draw.panel(g, x + 70, barY, barW, 10, RareTheme.withAlpha(accent and 0xFFFFFF, 120), accent)
            Draw.text(g, font, count.toString(), x + 76 + barW, barY, RareTheme.text)
            barY += 14
            if (barY > y + h - 20) break
        }

        // Luck note
        Draw.panel(g, x, y + h - 34, w, 28, RareTheme.bgRaised, RareTheme.border)
        Draw.text(g, font, "Luck analysis", x + 8, y + h - 28, RareTheme.cyan)
        Draw.text(
            g,
            font,
            "Compare live rates vs wiki odds once kill counters are wired.",
            x + 8,
            y + h - 16,
            RareTheme.textDim,
        )
    }

    private fun format(v: Double): String = when {
        v >= 1_000_000_000 -> "${"%.2f".format(v / 1_000_000_000)}b"
        v >= 1_000_000 -> "${"%.2f".format(v / 1_000_000)}m"
        v >= 1_000 -> "${"%.1f".format(v / 1_000)}k"
        else -> "%.0f".format(v)
    }
}
