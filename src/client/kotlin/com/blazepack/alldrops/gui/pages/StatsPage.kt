package com.blazepack.alldrops.gui.pages

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.catalog.DropOdds
import com.blazepack.alldrops.gui.ItemIcons
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.ProgressStore
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import kotlin.math.ln

class StatsPage : RarePage {
    private var luckScroll = 0

    private data class LuckRow(
        val id: String,
        val name: String,
        val category: String,
        val oneIn: Int,
        val per: String,
        val count: Int,
        val score: Double,
        val verdict: String,
        val verdictColor: Int,
    )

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

        // Distribution — cleaner tracked bars
        val distY = y + 108
        Draw.text(g, font, "Drop distribution", x, distY, RareTheme.textMuted)
        val byCat = history.groupingBy { it.category.ifBlank { "misc" } }.eachCount()
        val max = byCat.values.maxOrNull()?.coerceAtLeast(1) ?: 1
        val labelW = 64
        val countW = 28
        val barW = (w - labelW - countW - 12).coerceAtLeast(40)
        var barY = distY + 14
        val distEnd = (y + h * 0.42).toInt().coerceAtMost(y + 200)
        for ((cat, count) in byCat.entries.sortedByDescending { it.value }) {
            if (barY + 14 > distEnd) break
            val accent = RareTheme.categoryAccent(cat)
            val frac = count.toFloat() / max
            Draw.text(g, font, cat.replaceFirstChar { it.titlecase() }, x, barY + 1, RareTheme.textMuted)
            Draw.bar(g, x + labelW, barY, barW, 10, frac, RareTheme.withAlpha(accent and 0xFFFFFF, 200))
            Draw.text(g, font, count.toString(), x + labelW + barW + 6, barY + 1, RareTheme.text)
            barY += 14
        }
        if (byCat.isEmpty()) {
            Draw.text(g, font, "No history yet", x, barY, RareTheme.textDim)
            barY += 14
        }

        // Luck analysis
        val luckY = barY + 10
        val luckH = (y + h - luckY).coerceAtLeast(60)
        Draw.panel(g, x, luckY, w, luckH, RareTheme.bgPanel, RareTheme.cyan)
        Draw.text(g, font, "Luck analysis", x + 8, luckY + 6, RareTheme.cyan)

        val rows = buildLuckRows()
        val overall = if (rows.isEmpty()) null else rows.map { it.score }.average()
        val overallLabel = when {
            overall == null -> "No odds-linked drops yet"
            overall >= 1.25 -> "Lucky"
            overall >= 0.85 -> "Average"
            else -> "Dry"
        }
        val overallColor = when {
            overall == null -> RareTheme.textDim
            overall >= 1.25 -> RareTheme.green
            overall >= 0.85 -> RareTheme.gold
            else -> RareTheme.orange
        }
        Draw.text(
            g,
            font,
            if (overall == null) overallLabel else "Overall: $overallLabel (${"%.0f".format(overall * 100)}% of expected)",
            x + 8,
            luckY + 18,
            overallColor,
        )
        Draw.text(
            g,
            font,
            "Wiki odds vs logged counts · live kill rates unlock with counters",
            x + 8,
            luckY + 30,
            RareTheme.textDim,
        )

        val headerY = luckY + 44
        Draw.text(g, font, "Item", x + 24, headerY, RareTheme.textMuted)
        Draw.text(g, font, "Odds", x + w / 2 - 20, headerY, RareTheme.textMuted)
        Draw.text(g, font, "Logged", x + w * 2 / 3, headerY, RareTheme.textMuted)
        Draw.text(g, font, "Luck", x + w - 50, headerY, RareTheme.textMuted)

        val listTop = headerY + 12
        val rowH = 16
        val visible = ((luckY + luckH - 6 - listTop) / rowH).coerceAtLeast(1)
        val maxScroll = (rows.size - visible).coerceAtLeast(0)
        luckScroll = luckScroll.coerceIn(0, maxScroll)

        g.enableScissor(x + 2, listTop, x + w - 2, luckY + luckH - 4)
        var drawn = 0
        for (i in luckScroll until (luckScroll + visible).coerceAtMost(rows.size)) {
            val row = rows[i]
            val ry = listTop + drawn * rowH
            val bg = if (drawn % 2 == 0) RareTheme.bgRaised else RareTheme.bgCardDim
            g.fill(x + 4, ry, x + w - 4, ry + rowH - 1, bg)
            ItemIcons.draw(g, row.id, row.category, x + 6, ry, 14)
            Draw.text(g, font, truncate(font, row.name, w / 2 - 50), x + 24, ry + 3, RareTheme.text)
            Draw.text(g, font, row.oneIn.let { "1/$it" }, x + w / 2 - 20, ry + 3, RareTheme.textMuted)
            Draw.text(g, font, "×${row.count}", x + w * 2 / 3, ry + 3, RareTheme.text)
            Draw.text(g, font, row.verdict, x + w - 50, ry + 3, row.verdictColor)
            drawn++
        }
        g.disableScissor()

        if (rows.isEmpty()) {
            Draw.text(
                g,
                font,
                "Log rare drops to compare them against wiki base odds.",
                x + 8,
                listTop + 8,
                RareTheme.textDim,
            )
        }
    }

    override fun mouseScrolled(mx: Double, my: Double, sx: Double, sy: Double, x: Int, y: Int, w: Int, h: Int): Boolean {
        luckScroll = (luckScroll - sy.toInt()).coerceAtLeast(0)
        return true
    }

    private fun buildLuckRows(): List<LuckRow> {
        val counts = linkedMapOf<String, Int>()
        for (e in DropHistoryStore.all()) {
            counts[e.id] = (counts[e.id] ?: 0) + 1
        }
        // Also fold ProgressStore counts so obtained-without-history still shows
        for (entry in DropCatalog.all()) {
            val got = ProgressStore.get(entry.safeId)?.count ?: 0
            if (got > 0) counts[entry.safeId] = maxOf(counts[entry.safeId] ?: 0, got)
        }

        val rows = mutableListOf<LuckRow>()
        for ((id, count) in counts) {
            val odd = DropOdds.get(id) ?: continue
            val entry = DropCatalog.all().find { it.safeId == id }
            val name = entry?.safeName ?: id
            val cat = entry?.safeCategory ?: "misc"
            // Without kill counters: score from rarity of the drop relative to how many times it appeared
            // in the log vs how rare it is (rarer + obtained = luckier signal).
            val rarityWeight = ln(odd.oneIn.toDouble()).coerceAtLeast(1.0)
            val score = (count * rarityWeight) / ln(1000.0)
            val (verdict, color) = when {
                odd.oneIn >= 5000 && count >= 1 -> "Lucky" to RareTheme.green
                odd.oneIn >= 500 && count >= 2 -> "Lucky" to RareTheme.green
                odd.oneIn >= 200 && count >= 1 -> "Avg" to RareTheme.gold
                count >= 3 -> "Hot" to RareTheme.cyan
                else -> "Avg" to RareTheme.textMuted
            }
            rows += LuckRow(id, name, cat, odd.oneIn, odd.per, count, score, verdict, color)
        }
        return rows.sortedByDescending { it.oneIn }
    }

    private fun truncate(font: Font, s: String, maxW: Int): String {
        if (font.width(s) <= maxW) return s
        var cut = s
        while (cut.isNotEmpty() && font.width("$cut…") > maxW) cut = cut.dropLast(1)
        return "$cut…"
    }

    private fun format(v: Double): String = when {
        v >= 1_000_000_000 -> "${"%.2f".format(v / 1_000_000_000)}b"
        v >= 1_000_000 -> "${"%.2f".format(v / 1_000_000)}m"
        v >= 1_000 -> "${"%.1f".format(v / 1_000)}k"
        else -> "%.0f".format(v)
    }
}
