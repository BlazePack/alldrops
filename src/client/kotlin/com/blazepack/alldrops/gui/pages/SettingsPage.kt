package com.blazepack.alldrops.gui.pages

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.gui.layout.Rect
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.Motion
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.PriceStatus
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore
import com.blazepack.alldrops.progress.SettingsStore
import com.blazepack.alldrops.rates.DropRates
import com.blazepack.alldrops.rates.RemoteData

class SettingsPage : RarePage {
    private var confirmClear = false
    private var clearedFlash = 0L

    override fun render(ctx: PageContext) {
        val g = ctx.g
        val font = ctx.font
        val (x, y, w, _) = ctx.bounds
        Draw.text(g, font, "Settings", x, y, RareTheme.gold)
        val s = SettingsStore.settings

        var row = y + 18
        row = toggle(ctx, x, row, w, "Enable drop tracking", s.trackingEnabled) {
            SettingsStore.update { trackingEnabled = !trackingEnabled }
        }
        row = toggle(ctx, x, row, w, "Drop notifications", s.notificationsEnabled) {
            SettingsStore.update { notificationsEnabled = !notificationsEnabled }
        }
        row = toggle(ctx, x, row, w, "Notification sounds", s.soundEnabled) {
            SettingsStore.update { soundEnabled = !soundEnabled }
        }
        row = toggle(ctx, x, row, w, "Download Vincent's dyes + drop-rate updates", s.remoteDataEnabled) {
            SettingsStore.update { remoteDataEnabled = !remoteDataEnabled }
        }
        row = toggle(ctx, x, row, w, "Count drops outside Hypixel (testing only)", s.detectOnAnyServer) {
            SettingsStore.update { detectOnAnyServer = !detectOnAnyServer }
        }
        row = stepper(ctx, x, row, w, "Group an item's history above", "${s.historyGroupThreshold.coerceAtLeast(1)} records", THRESHOLDS) { dir ->
            val cur = THRESHOLDS.indexOfFirst { it >= s.historyGroupThreshold }.let { if (it < 0) THRESHOLDS.lastIndex else it }
            val next = THRESHOLDS[(cur + dir + THRESHOLDS.size) % THRESHOLDS.size]
            SettingsStore.update { historyGroupThreshold = next }
        }

        row += 10
        Draw.text(g, font, "Data", x, row, RareTheme.textMuted)
        row += 14

        val now = System.currentTimeMillis()
        val flashing = now - clearedFlash < 2000
        val clearLabel = when {
            flashing -> "Cleared all data"
            confirmClear -> "Click again to confirm"
            else -> "Clear ALL progress + history"
        }
        val clearAccent = when {
            flashing -> RareTheme.green
            confirmClear -> RareTheme.red
            else -> RareTheme.orange
        }
        val clearRect = Rect(x, row, minOf(200, w), 18)
        button(ctx, clearRect, clearLabel, clearAccent)
        ctx.hits.add(clearRect) { b ->
            if (b != 0) return@add false
            if (confirmClear) {
                ProgressStore.clearAll()
                DropHistoryStore.clear()
                confirmClear = false
                clearedFlash = System.currentTimeMillis()
            } else {
                confirmClear = true
            }
            true
        }
        row += 24

        val refreshing = PriceStore.status == PriceStatus.Refreshing
        val refreshRect = Rect(x, row, minOf(160, w), 18)
        button(ctx, refreshRect, if (refreshing) "Refreshing…" else "Refresh live prices", RareTheme.cyan)
        ctx.hits.add(refreshRect) { b ->
            if (b != 0) return@add false
            PriceStore.refreshAsync(force = true)
            true
        }
        val statusX = refreshRect.right + 8
        Draw.textFit(
            g, font, PriceStore.statusLine(now), statusX, row + 5, x + w - statusX,
            if (PriceStore.status is PriceStatus.Failed) RareTheme.orange else RareTheme.textMuted,
        )
        row += 22

        val years = DropRates.vincentYears()
        val remoteLine = buildString {
            append("Vincent's dyes known for years ")
            append(if (years.isEmpty()) "none" else "${years.first()}–${years.last()}")
            when {
                RemoteData.lastError != null -> append(" · update failed (${RemoteData.lastError})")
                RemoteData.lastFetched > 0 -> append(" · updated ${(now - RemoteData.lastFetched) / 60_000} min ago")
            }
        }
        Draw.textFit(g, font, remoteLine, x, row, w, if (RemoteData.lastError != null) RareTheme.orange else RareTheme.textMuted)
        row += 16

        // Load problems: tell the player when a file was unreadable and where the backup went.
        val problems = listOfNotNull(
            ProgressStore.loadProblem?.let { "Progress: $it" },
            DropHistoryStore.loadProblem?.let { "History: $it" },
        ) + DropCatalog.loadErrors.take(3).map { "Catalog: $it" }
        if (problems.isNotEmpty()) {
            val boxH = 12 + problems.size * 11
            Draw.panel(g, x, row, w, boxH, RareTheme.bgRaised, RareTheme.red)
            problems.forEachIndexed { i, p -> Draw.textFit(g, font, p, x + 8, row + 6 + i * 11, w - 16, RareTheme.orange) }
            row += boxH + 6
        }

        Draw.panel(g, x, row, w, 64, RareTheme.bgRaised, RareTheme.border)
        Draw.text(g, font, "Storage", x + 8, row + 8, RareTheme.text)
        Draw.textFit(g, font, "Progress: config/alldrops/progress.json", x + 8, row + 20, w - 16, RareTheme.textDim)
        Draw.textFit(g, font, "History: history.json · Prices: prices.json", x + 8, row + 32, w - 16, RareTheme.textDim)
        Draw.textFit(g, font, "Daily backups (last 7 days): config/alldrops/backups/", x + 8, row + 44, w - 16, RareTheme.textDim)
        row += 72

        val obtained = ProgressStore.obtainedCount()
        val history = DropHistoryStore.all().size
        Draw.textFit(
            g, font,
            "Currently tracked: $obtained obtained · $history history events · value ${PriceStore.format(PriceStore.totalObtainedValue())}",
            x, row, w, RareTheme.textMuted,
        )
        row += 14
        Draw.textFit(
            g, font,
            "Keys: Tab sections · ↑↓ PgUp/PgDn scroll · S sort · R reverse · M missing · Esc back",
            x, row, w, RareTheme.textDim,
        )
    }

    private fun button(ctx: PageContext, r: Rect, label: String, accent: Int) =
        com.blazepack.alldrops.gui.DropGrid.button(ctx, r, label, accent, key = "settings:${r.y}")

    /** A row whose value cycles: left-click for the next value, right-click for the previous one. */
    private fun stepper(ctx: PageContext, x: Int, y: Int, w: Int, label: String, value: String, values: List<Int>, onStep: (Int) -> Unit): Int {
        val g = ctx.g
        val font = ctx.font
        val r = Rect(x, y, w, 18)
        val h = Motion.hover("stepper:$label", ctx.hovered(r))
        val press = Motion.pressAmount(r)
        val fill = Draw.lerpColor(Draw.lerpColor(RareTheme.bgPanel, RareTheme.bgHover, h), RareTheme.withAlpha(0x000000, 255), press * 0.25f)
        Draw.panel(g, x, y, w, 18, fill, Draw.lerpColor(RareTheme.border, RareTheme.purpleDim, h))
        val shown = "◀ $value ▶"
        val vw = font.width(shown)
        Draw.textFit(g, font, label, x + 8 + Math.round(h * 2f), y + 5, w - vw - 20, RareTheme.text)
        Draw.text(g, font, shown, x + w - vw - 8, y + 5, Draw.lerpColor(RareTheme.textMuted, RareTheme.cyan, h))
        if (ctx.hovered(r)) ctx.tooltip = listOf(
            "Up to this many records are listed one by one;" to RareTheme.text,
            "above it they are grouped by source or session." to RareTheme.text,
            "Left-click: more · right-click: fewer" to RareTheme.textMuted,
        )
        ctx.hits.add(r) { b ->
            when (b) {
                0 -> { onStep(1); true }
                1 -> { onStep(-1); true }
                else -> false
            }
        }
        return y + 22
    }

    private fun toggle(ctx: PageContext, x: Int, y: Int, w: Int, label: String, on: Boolean, onToggle: () -> Unit): Int {
        val g = ctx.g
        val font = ctx.font
        val r = Rect(x, y, w, 18)
        val h = Motion.hover("toggle:$label", ctx.hovered(r))
        val press = Motion.pressAmount(r)
        val fill = Draw.lerpColor(Draw.lerpColor(RareTheme.bgPanel, RareTheme.bgHover, h), RareTheme.withAlpha(0x000000, 255), press * 0.25f)
        Draw.panel(g, x, y, w, 18, fill, Draw.lerpColor(RareTheme.border, RareTheme.purpleDim, h))
        Draw.textFit(g, font, label, x + 8 + Math.round(h * 2f), y + 5, w - 54, RareTheme.text)
        // Switch: the knob slides and the track colour fades between off and on.
        val bx = x + w - 36
        val onAmount = Motion.hover("toggle-on:$label", on, 150f)
        val track = Draw.lerpColor(RareTheme.bgRaised, RareTheme.withAlpha(0x5CFF9A, 80), onAmount)
        Draw.panel(g, bx, y + 3, 28, 12, track, Draw.lerpColor(RareTheme.border, RareTheme.green, onAmount))
        val knobX = bx + 2 + Math.round(onAmount * 14f)
        Draw.rfill(g, knobX, y + 5, 12, 8, Draw.lerpColor(RareTheme.textDim, RareTheme.green, onAmount))
        ctx.hits.add(r) { b ->
            if (b != 0) return@add false
            onToggle()
            true
        }
        return y + 22
    }

    companion object {
        private val THRESHOLDS = listOf(5, 10, 20, 50, 100)
    }
}
