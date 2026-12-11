package com.blazepack.alldrops.gui.pages

import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore
import com.blazepack.alldrops.progress.SettingsStore
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.input.MouseButtonEvent

class SettingsPage : RarePage {
    private var confirmClear = false
    private var clearedFlash = 0L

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
        Draw.text(g, font, "Settings", x, y, RareTheme.gold)
        val s = SettingsStore.settings

        var row = y + 18
        row = toggle(g, font, x, row, w, "Enable drop tracking", s.trackingEnabled, mouseX, mouseY)
        row = toggle(g, font, x, row, w, "Drop notifications", s.notificationsEnabled, mouseX, mouseY)
        row = toggle(g, font, x, row, w, "Notification sounds", s.soundEnabled, mouseX, mouseY)

        row += 10
        Draw.text(g, font, "Data", x, row, RareTheme.textMuted)
        row += 14

        val clearLabel = when {
            System.currentTimeMillis() - clearedFlash < 2000 -> "Cleared all data"
            confirmClear -> "Click again to confirm"
            else -> "Clear ALL progress + history"
        }
        val clearAccent = when {
            System.currentTimeMillis() - clearedFlash < 2000 -> RareTheme.green
            confirmClear -> RareTheme.red
            else -> RareTheme.orange
        }
        Draw.panel(g, x, row, 200, 18, RareTheme.bgPanel, clearAccent)
        Draw.centered(g, font, clearLabel, x + 100, row + 5, RareTheme.text)
        row += 24

        Draw.panel(g, x, row, 160, 18, RareTheme.bgPanel, RareTheme.cyan)
        Draw.centered(g, font, "Refresh live prices", x + 80, row + 5, RareTheme.text)
        row += 28

        Draw.panel(g, x, row, w, 52, RareTheme.bgRaised, RareTheme.border)
        Draw.text(g, font, "Storage", x + 8, row + 8, RareTheme.text)
        Draw.text(
            g,
            font,
            "Progress: config/alldrops/progress.json",
            x + 8,
            row + 20,
            RareTheme.textDim,
        )
        Draw.text(
            g,
            font,
            "History: history.json · Prices: prices.json",
            x + 8,
            row + 32,
            RareTheme.textDim,
        )
        row += 60

        val obtained = ProgressStore.obtainedCount()
        val history = DropHistoryStore.all().size
        Draw.text(
            g,
            font,
            "Currently tracked: $obtained obtained · $history history events · value ${PriceStore.format(PriceStore.totalObtainedValue())}",
            x,
            row,
            RareTheme.textMuted,
        )
    }

    private fun toggle(
        g: GuiGraphicsExtractor,
        font: Font,
        x: Int,
        y: Int,
        w: Int,
        label: String,
        on: Boolean,
        mx: Int,
        my: Int,
    ): Int {
        val hovered = Draw.hit(mx.toDouble(), my.toDouble(), x, y, w, 18)
        Draw.panel(g, x, y, w, 18, if (hovered) RareTheme.bgHover else RareTheme.bgPanel, RareTheme.border)
        Draw.text(g, font, label, x + 8, y + 5, RareTheme.text)
        val bx = x + w - 36
        Draw.panel(g, bx, y + 3, 28, 12, if (on) RareTheme.withAlpha(0x5CFF9A, 80) else RareTheme.bgRaised, if (on) RareTheme.green else RareTheme.border)
        Draw.centered(g, font, if (on) "ON" else "OFF", bx + 14, y + 5, if (on) RareTheme.green else RareTheme.textDim)
        return y + 22
    }

    fun onClick(font: Font, x: Int, y: Int, w: Int, event: MouseButtonEvent): Boolean {
        if (event.button() != 0) return false
        val mx = event.x()
        val my = event.y()
        var row = y + 18
        fun hitRow(): Boolean {
            val hit = Draw.hit(mx, my, x, row, w, 18)
            row += 22
            return hit
        }
        if (hitRow()) {
            SettingsStore.update { trackingEnabled = !trackingEnabled }
            return true
        }
        if (hitRow()) {
            SettingsStore.update { notificationsEnabled = !notificationsEnabled }
            return true
        }
        if (hitRow()) {
            SettingsStore.update { soundEnabled = !soundEnabled }
            return true
        }
        row += 24
        if (Draw.hit(mx, my, x, row, 200, 18)) {
            if (confirmClear) {
                ProgressStore.clearAll()
                DropHistoryStore.clear()
                confirmClear = false
                clearedFlash = System.currentTimeMillis()
            } else {
                confirmClear = true
            }
            return true
        }
        row += 24
        if (Draw.hit(mx, my, x, row, 160, 18)) {
            PriceStore.refreshAsync(force = true)
            return true
        }
        return false
    }
}
