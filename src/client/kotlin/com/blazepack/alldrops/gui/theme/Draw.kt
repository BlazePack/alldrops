package com.blazepack.alldrops.gui.theme

import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * Drawing primitives. Surfaces have softened corners (corner pixels left out and blended),
 * soft multi-layer shadows and a faint top highlight, instead of hard square boxes.
 */
object Draw {
    // ---------- surfaces ----------

    /** Rounded rect fill: corner pixels left out so edges read as rounded at every GUI scale. */
    fun rfill(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, color: Int) {
        if (w <= 2 || h <= 2) {
            g.fill(x, y, x + w, y + h, color)
            return
        }
        g.fill(x + 1, y, x + w - 1, y + h, color)
        g.fill(x, y + 1, x + 1, y + h - 1, color)
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color)
    }

    /** 1px rounded outline (no corner pixels). */
    fun routline(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, color: Int) {
        if (w <= 2 || h <= 2) return
        g.fill(x + 1, y, x + w - 1, y + 1, color)
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, color)
        g.fill(x, y + 1, x + 1, y + h - 1, color)
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color)
    }

    /** Standard surface: rounded fill, rounded border, faint top highlight for depth. */
    fun panel(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, fill: Int, border: Int = RareTheme.border) {
        rfill(g, x, y, w, h, fill)
        if (h > 6) g.fill(x + 2, y + 1, x + w - 2, y + 2, RareTheme.withAlpha(0xFFFFFF, 14))
        routline(g, x, y, w, h, border)
    }

    /** Soft drop shadow under a surface (three fading layers offset downwards). */
    fun shadow(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, strength: Int = 70) {
        rfill(g, x - 1, y + 1, w + 2, h + 2, RareTheme.withAlpha(0x000000, strength / 3))
        rfill(g, x, y + 1, w, h + 2, RareTheme.withAlpha(0x000000, strength / 2))
        rfill(g, x, y + 1, w, h + 1, RareTheme.withAlpha(0x000000, strength))
    }

    /** Elevated surface: shadow + panel. */
    fun card(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, fill: Int, border: Int) {
        shadow(g, x, y, w, h)
        panel(g, x, y, w, h, fill, border)
    }

    /** Accent glow: a few translucent rounded rings around the surface. */
    fun glowPanel(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, fill: Int, glow: Int) {
        val rgb = glow and 0xFFFFFF
        rfill(g, x - 2, y - 2, w + 4, h + 4, RareTheme.withAlpha(rgb, 14))
        rfill(g, x - 1, y - 1, w + 2, h + 2, RareTheme.withAlpha(rgb, 34))
        panel(g, x, y, w, h, fill, glow)
    }

    /** Vertical gradient using horizontal bands (works on every renderer). */
    fun vgradient(g: GuiGraphicsExtractor, x: Int, y: Int, w: Int, h: Int, top: Int, bottom: Int) {
        if (h <= 0) return
        val bands = h.coerceAtMost(32)
        for (i in 0 until bands) {
            val y0 = y + h * i / bands
            val y1 = y + h * (i + 1) / bands
            g.fill(x, y0, x + w, y1, lerpColor(top, bottom, i / (bands - 1f).coerceAtLeast(1f)))
        }
    }

    fun lerpColor(a: Int, b: Int, t: Float): Int {
        val tt = t.coerceIn(0f, 1f)
        fun ch(shift: Int) = (((a ushr shift) and 0xFF) + (((b ushr shift) and 0xFF) - ((a ushr shift) and 0xFF)) * tt).toInt() and 0xFF
        return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    // ---------- text ----------

    fun text(g: GuiGraphicsExtractor, font: Font, s: String, x: Int, y: Int, color: Int) {
        g.text(font, s, x, y, color, false)
    }

    fun text(g: GuiGraphicsExtractor, font: Font, c: Component, x: Int, y: Int, color: Int) {
        g.text(font, c, x, y, color, false)
    }

    /** Text with a 1px soft shadow, for headings on busy backgrounds. */
    fun heading(g: GuiGraphicsExtractor, font: Font, s: String, x: Int, y: Int, color: Int) {
        g.text(font, s, x + 1, y + 1, RareTheme.withAlpha(0x000000, 120), false)
        g.text(font, s, x, y, color, false)
    }

    fun centered(g: GuiGraphicsExtractor, font: Font, s: String, cx: Int, y: Int, color: Int) {
        g.text(font, s, cx - font.width(s) / 2, y, color, false)
    }

    fun hit(mx: Double, my: Double, x: Int, y: Int, w: Int, h: Int): Boolean =
        mx >= x && mx < x + w && my >= y && my < y + h

    /** Cuts [s] with an ellipsis so it fits in [maxW] pixels (binary search). */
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

    fun textFit(g: GuiGraphicsExtractor, font: Font, s: String, x: Int, y: Int, maxW: Int, color: Int) {
        text(g, font, fit(font, s, maxW), x, y, color)
    }

    fun centeredFit(g: GuiGraphicsExtractor, font: Font, s: String, cx: Int, y: Int, maxW: Int, color: Int) {
        centered(g, font, fit(font, s, maxW), cx, y, color)
    }

    /** Greedy word wrap to [maxW] pixels. Keeps § colour codes intact (the font renders them). */
    fun wrap(font: Font, s: String, maxW: Int): List<String> {
        if (font.width(s) <= maxW || maxW <= 20) return listOf(s)
        val out = mutableListOf<String>()
        var line = StringBuilder()
        var lastColor = ""
        for (word in s.split(' ')) {
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (font.width(candidate) > maxW && line.isNotEmpty()) {
                out += line.toString()
                lastColor = Regex("§[0-9a-fk-or]").findAll(line).lastOrNull()?.value ?: lastColor
                line = StringBuilder(lastColor + word)
            } else {
                line = StringBuilder(candidate)
            }
        }
        if (line.isNotEmpty()) out += line.toString()
        return out
    }

    /** Tooltip near the cursor, flipped to stay on screen. Lines are (text, color). */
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
        val w = fitted.maxOf { font.width(it.first) } + 12
        val h = fitted.size * 10 + 8
        var x = mx + 10
        var y = my + 6
        if (x + w > screenW - 2) x = (mx - 10 - w).coerceAtLeast(2)
        if (y + h > screenH - 2) y = (screenH - 2 - h).coerceAtLeast(2)
        card(g, x, y, w, h, RareTheme.withAlpha(0x0E0F18, 245), RareTheme.purpleDim)
        fitted.forEachIndexed { i, (t, c) -> text(g, font, t, x + 6, y + 5 + i * 10, c) }
    }

    // ---------- meters ----------

    /**
     * Anti-aliased progress ring: each pixel's coverage of the ring edge becomes its alpha,
     * so the circle is smooth instead of a jagged string of dots.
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
        val outer = radius + 0.5f
        val inner = outer - thickness
        val sweep = progress.coerceIn(0f, 1f) * 2f * PI.toFloat()
        val r = radius + 1
        for (py in -r..r) {
            for (px in -r..r) {
                val fx = px + 0.5f
                val fy = py + 0.5f
                val d = sqrt(fx * fx + fy * fy)
                val cover = ((outer - d + 0.5f).coerceIn(0f, 1f)) * ((d - inner + 0.5f).coerceIn(0f, 1f))
                if (cover <= 0.02f) continue
                // Angle clockwise from 12 o'clock.
                var a = atan2(fx, -fy)
                if (a < 0) a += 2f * PI.toFloat()
                val base = if (a <= sweep && progress > 0f) fill else track
                val alpha = (((base ushr 24) and 0xFF) * cover).toInt()
                g.fill(cx + px, cy + py, cx + px + 1, cy + py + 1, (alpha shl 24) or (base and 0xFFFFFF))
            }
        }
    }

    /** Rounded progress bar with a muted track. */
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
        rfill(g, x, y, w, h, track)
        val fw = (w * fraction.coerceIn(0f, 1f)).toInt().coerceAtLeast(if (fraction > 0f) 3 else 0)
        if (fw > 0) {
            rfill(g, x, y, fw, h, fill)
            g.fill(x + 1, y, x + fw - 1, y + 1, RareTheme.withAlpha(0xFFFFFF, 40))
        }
    }

    // ---------- animation ----------

    fun easeOutCubic(t: Float): Float {
        val u = 1f - t.coerceIn(0f, 1f)
        return 1f - u * u * u
    }

    fun easeInOutCubic(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return if (x < 0.5f) 4f * x * x * x else 1f - Math.pow((-2.0 * x + 2.0), 3.0).toFloat() / 2f
    }
}
