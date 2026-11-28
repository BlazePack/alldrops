package com.blazepack.alldrops.gui

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.progress.ProgressStore
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component

/**
 * Tabbed rare-drop collection book.
 * Visual polish (textures, rarity glows, unlock motion) lands in the GUI phase —
 * this stub proves catalog + progress wiring.
 */
class CollectionScreen : Screen(Component.literal("AllDrops")) {
    private var tabIndex = 0
    private val tabs: List<String> get() = listOf("overview") + DropCatalog.categories().sorted()

    override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        renderBackground(graphics, mouseX, mouseY, delta)
        super.render(graphics, mouseX, mouseY, delta)

        val cx = width / 2
        graphics.drawCenteredString(font, "AllDrops Collection", cx, 20, 0xE8C87A)
        graphics.drawCenteredString(
            font,
            "${ProgressStore.obtainedCount()} / ${DropCatalog.entryCount()} rare drops",
            cx,
            34,
            0xA8B8C8,
        )

        // Tab strip
        var x = 20
        tabs.forEachIndexed { i, tab ->
            val label = tab.replaceFirstChar { it.titlecase() }
            val color = if (i == tabIndex) 0x55E0C0 else 0x6A7A8A
            graphics.drawString(font, label, x, 52, color)
            x += font.width(label) + 14
        }

        val active = tabs.getOrNull(tabIndex) ?: "overview"
        var y = 78
        if (active == "overview") {
            for (cat in DropCatalog.categories().sorted()) {
                val entries = DropCatalog.entriesIn(cat)
                val got = entries.count { ProgressStore.isObtained(it.id) }
                graphics.drawString(font, "${cat.replaceFirstChar { it.titlecase() }}: $got / ${entries.size}", 40, y, 0xD0D8E0)
                y += 12
                if (y > height - 40) break
            }
        } else {
            for (entry in DropCatalog.entriesIn(active)) {
                val obtained = ProgressStore.isObtained(entry.id)
                val color = if (obtained) rarityColor(entry.rarity) else 0x3A4550
                val mark = if (obtained) "◆" else "◇"
                graphics.drawString(font, "$mark ${entry.name}", 40, y, color)
                y += 12
                if (y > height - 40) break
            }
        }
    }

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (button == 0 && mouseY >= 50 && mouseY <= 64) {
            var x = 20
            tabs.forEachIndexed { i, tab ->
                val label = tab.replaceFirstChar { it.titlecase() }
                val w = font.width(label)
                if (mouseX >= x && mouseX <= x + w) {
                    tabIndex = i
                    return true
                }
                x += w + 14
            }
        }
        return super.mouseClicked(mouseX, mouseY, button)
    }

    private fun rarityColor(rarity: String): Int = when (rarity) {
        "COMMON" -> 0xFFFFFF
        "UNCOMMON" -> 0x55FF55
        "RARE" -> 0x5555FF
        "EPIC" -> 0xAA00AA
        "LEGENDARY" -> 0xFFAA00
        "MYTHIC" -> 0xFF55FF
        "SPECIAL" -> 0xFF5555
        else -> 0xD0D8E0
    }
}
