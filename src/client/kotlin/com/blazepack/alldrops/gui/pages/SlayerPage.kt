package com.blazepack.alldrops.gui.pages

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.ProgressStore
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor

class SlayerPage : RarePage {
    private data class Boss(
        val name: String,
        val accent: Int,
        val keywords: List<String>,
    )

    private val bosses = listOf(
        Boss("Revenant Horror", RareTheme.green, listOf("revenant", "scythe", "warden", "shredded", "severed", "foul", "beheaded", "pestilence", "undead", "matcha")),
        Boss("Tarantula Broodfather", RareTheme.orange, listOf("tarantula", "mosquito", "wasp", "snail", "primordial", "snake", "fly_swatter", "brick")),
        Boss("Sven Packmaster", RareTheme.cyan, listOf("overflux", "red_claw", "couture", "grizzly", "celeste")),
        Boss("Voidgloom Seraph", RareTheme.purple, listOf("judgement", "end_stone", "chalice", "sinseeker", "etherwarp", "endersnake", "byzantium")),
        Boss("Inferno Demonlord", RareTheme.red, listOf("archfiend", "wilson", "subzero", "gabagool", "flame")),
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
        Draw.text(g, font, "Slayer Tracker", x, y, RareTheme.gold)
        Draw.text(g, font, "Per-boss rare drop collection", x + font.width("Slayer Tracker") + 8, y, RareTheme.textMuted)

        val cardW = (w - 8) / 2
        val cardH = 78
        bosses.forEachIndexed { i, boss ->
            val col = i % 2
            val row = i / 2
            val cx = x + col * (cardW + 8)
            val cy = y + 16 + row * (cardH + 8)
            if (cy + cardH > y + h) return@forEachIndexed

            val drops = slayerDrops(boss)
            val got = drops.count { ProgressStore.isObtained(it.safeId) }
            val pct = if (drops.isEmpty()) 0f else got.toFloat() / drops.size

            Draw.glowPanel(g, cx, cy, cardW, cardH, RareTheme.bgPanel, boss.accent)
            Draw.text(g, font, boss.name, cx + 10, cy + 8, RareTheme.text)
            Draw.text(g, font, "$got / ${drops.size} rares", cx + 10, cy + 20, RareTheme.textMuted)

            // meter bar
            val barX = cx + 10
            val barY = cy + 36
            val barW = cardW - 20
            Draw.panel(g, barX, barY, barW, 8, RareTheme.bgRaised, RareTheme.border)
            val fillW = (barW * pct).toInt().coerceAtLeast(if (pct > 0) 2 else 0)
            if (fillW > 0) g.fill(barX + 1, barY + 1, barX + fillW - 1, barY + 7, boss.accent)

            val recent = DropHistoryStore.all().filter { hist ->
                drops.any { it.safeId == hist.id } || boss.keywords.any { k -> hist.name.lowercase().contains(k) || hist.id.lowercase().contains(k) }
            }.take(2)
            if (recent.isEmpty()) {
                Draw.text(g, font, "No logged drops yet", cx + 10, cy + 52, RareTheme.textDim)
            } else {
                recent.forEachIndexed { ri, hist ->
                    Draw.text(g, font, "• ${hist.name}", cx + 10, cy + 50 + ri * 11, RareTheme.rarityColor(hist.rarity))
                }
            }

            Draw.centered(g, font, "${(pct * 100).toInt()}%", cx + cardW - 22, cy + 8, boss.accent)
        }
    }

    private fun slayerDrops(boss: Boss) = DropCatalog.entriesIn("slayers").filter { entry ->
        val blob = (entry.safeId + " " + entry.safeName + " " + entry.safeSources.joinToString(" ")).lowercase()
        boss.keywords.any { blob.contains(it) }
    }
}
