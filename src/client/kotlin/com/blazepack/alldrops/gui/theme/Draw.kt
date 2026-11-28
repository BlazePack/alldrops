package com.blazepack.alldrops.gui.theme

import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.network.chat.Component
import kotlin.math.cos
import kotlin.math.min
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

    /** Simple ring progress using short radial segments (no fancy GL). */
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
        val steps = 48
        val filled = (steps * progress.coerceIn(0f, 1f)).toInt()
        for (i in 0 until steps) {
            val a0 = Math.PI * 2.0 * i / steps - Math.PI / 2
            val a1 = Math.PI * 2.0 * (i + 1) / steps - Math.PI / 2
            val color = if (i < filled) fill else track
            for (t in 0 until thickness) {
                val r = radius - t
                val x0 = cx + (cos(a0) * r).toInt()
                val y0 = cy + (sin(a0) * r).toInt()
                val x1 = cx + (cos(a1) * r).toInt()
                val y1 = cy + (sin(a1) * r).toInt()
                g.fill(min(x0, x1), min(y0, y1), min(x0, x1) + 2, min(y0, y1) + 2, color)
            }
        }
    }
}
