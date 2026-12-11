package com.blazepack.alldrops.gui.theme

import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

object Draw {
    fun panel(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, fill: Int, border: Int = RareTheme.border) {
        g.fill(x, y, x + w, y + h, fill)
        g.outline(x, y, w, h, border)
    }

    fun glowPanel(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, fill: Int, glow: Int) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, RareTheme.withAlpha(glow and 0xFFFFFF, 55))
        panel(g, x, y, w, h, fill, glow)
    }

    fun text(g: GuiGraphicsExtractor, font: Font, s: String, x: Int, y: Int, color: Int) {
        g.text(font, s, x, y, color, false)
    }

    fun text(g: GuiGraphicsExtractor, font: Font, c: Component, x: Int, y: Int, color: Int) {
        g.text(font, c, x, y, color, false)
    }

    fun centered(g: GuiGraphicsExtractor, font: Font, s: String, cx: Int, y: Int, color: Int) {
        g.centeredText(font, s, cx, y, color)
    }

    fun hit(mx: Double, my: Double, x: Int, y: Int, w: Int, h: Int): Boolean =
        mx >= x && mx < x + w && my >= y && my < y + h

    /** Cuts [s] with an ellipsis so it fits in [maxW] pixels (binary search, not char-by-char). */
    fun fit(font: Font, s: String, maxW: Int): String {
        if (maxW <= 0) return ""
        if (font.width(s) <= maxW) return s
        var lo = 0
        var hi = s.length
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (font.width(s.substring(0, mid).trimEnd() + "…") <= maxW) lo = mid else hi = mid - 1
        }
        return if (lo == 0) "…" else s.substring(0, lo).trimEnd() + "…"
    }

    /** Text clipped to [maxW] pixels. */
    fun textFit(g: GuiGraphicsExtractor, font: Font, s: String, x: Int, y: Int, maxW: Int, color: Int) {
        text(g, font, fit(font, s, maxW), x, y, color)
    }

    fun centeredFit(g: GuiGraphicsExtractor, font: Font, s: String, cx: Int, y: Int, maxW: Int, color: Int) {
        centered(g, font, fit(font, s, maxW), cx, y, color)
    }

    /**
     * Tooltip box near the cursor, flipped to stay inside the screen.
     * Lines are (text, color) pairs; long lines are clipped to [maxW].
     */
    fun tooltip(
        g: GuiGraphicsExtractor,
        font: Font,
        lines: List<Pair<String, Int>>,
        mx: Int,
        my: Int,
        screenW: Int,
        screenH: Int,
        maxW: Int = 220,
    ) {
        if (lines.isEmpty()) return
        val fitted = lines.map { (t, c) -> fit(font, t, maxW) to c }
        val w = fitted.maxOf { font.width(it.first) } + 10
        val h = fitted.size * 10 + 6
        var x = mx + 10
        var y = my + 6
        if (x + w > screenW - 2) x = (mx - 10 - w).coerceAtLeast(2)
        if (y + h > screenH - 2) y = (screenH - 2 - h).coerceAtLeast(2)
        panel(g, x, y, w, h, RareTheme.withAlpha(0x0B0C14, 240), RareTheme.purple)
        fitted.forEachIndexed { i, (t, c) -> text(g, font, t, x + 5, y + 4 + i * 10, c) }
    }

    /**
     * Smooth circular progress ring — dense 1px arc samples (not chunky radial dashes).
     */
    fun progressRing(
        g: GuiGraphicsExtractor,
        cx: Int,
        cy: Int,
        radius: Int,
        progress: Float,
        track: Int,
        fill: Int,
        thickness: Int = 3,
    ) {
        val samples = (radius * 12).coerceIn(180, 720)
        val filled = (samples * progress.coerceIn(0f, 1f)).roundToInt()
        for (i in 0 until samples) {
            val a = Math.PI * 2.0 * i / samples - Math.PI / 2
            val color = if (i < filled) fill else track
            for (t in 0 until thickness) {
                val r = (radius - t).toDouble()
                val x = cx + (cos(a) * r).roundToInt()
                val y = cy + (sin(a) * r).roundToInt()
                g.fill(x, y, x + 1, y + 1, color)
            }
        }
    }

    /** Horizontal bar with muted track + filled accent (cleaner than a bare rectangle). */
    fun bar(
        g: GuiGraphicsExtractor,
        x: Int,
        y: Int,
        w: Int,
        h: Int,
        fraction: Float,
        fill: Int,
        track: Int = RareTheme.bgRaised,
    ) {
        g.fill(x, y, x + w, y + h, track)
        g.outline(x, y, w, h, RareTheme.border)
        val fw = ((w - 2) * fraction.coerceIn(0f, 1f)).roundToInt().coerceAtLeast(if (fraction > 0f) 2 else 0)
        if (fw > 0) {
            g.fill(x + 1, y + 1, x + 1 + fw, y + h - 1, fill)
        }
    }
}
