package com.blazepack.alldrops.gui.theme

import com.blazepack.alldrops.gui.layout.Rect
import net.minecraft.client.gui.GuiGraphicsExtractor
import kotlin.math.sqrt

/**
 * Small, frame-rate independent animation helpers shared by every widget:
 * - [hover]: eased 0..1 amount per widget key, so highlights fade in and out instead of snapping.
 * - [smooth]: a value that glides toward a target (sliding nav indicator).
 * - press ripples: every click on a registered target (see [com.blazepack.alldrops.gui.layout.HitMap])
 *   starts a ripple at the cursor plus a short press flash, drawn by [drawPresses].
 *
 * Time comes from [frame], called once at the start of each rendered frame.
 */
object Motion {
    private const val HOVER_MS = 110f
    private const val RIPPLE_MS = 420L
    private const val FLASH_MS = 160L

    private var lastFrame = 0L
    /** Milliseconds since the previous frame (clamped, so a stall doesn't skip animations). */
    var dtMs = 16f
        private set

    private val hoverValues = HashMap<String, Float>()
    private val smoothValues = HashMap<String, Float>()

    private class Press(val rect: Rect, val x: Int, val y: Int, val at: Long, val color: Int, val layer: Int)

    private val presses = ArrayList<Press>()

    /** Which layer new presses belong to (0 = page, 1 = details view on top), so each is drawn under the right overlay. */
    var pressLayer = 0

    fun frame() {
        val now = System.nanoTime()
        dtMs = if (lastFrame == 0L) 16f else ((now - lastFrame) / 1_000_000f).coerceIn(0f, 50f)
        lastFrame = now
    }

    /** Eased hover amount for [key]: rises to 1 while [hovered], falls back to 0 otherwise. */
    fun hover(key: String, hovered: Boolean, ms: Float = HOVER_MS): Float {
        val cur = hoverValues[key] ?: 0f
        val next = (cur + (if (hovered) 1f else -1f) * dtMs / ms).coerceIn(0f, 1f)
        if (next == 0f) hoverValues.remove(key) else hoverValues[key] = next
        return Draw.easeOutCubic(next)
    }

    /** A value that glides toward [target] with exponential smoothing (time constant [tauMs]). */
    fun smooth(key: String, target: Float, tauMs: Float = 55f): Float {
        val cur = smoothValues[key] ?: target
        val k = 1f - Math.exp(-dtMs / tauMs.toDouble()).toFloat()
        var next = cur + (target - cur) * k
        if (Math.abs(target - next) < 0.25f) next = target
        smoothValues[key] = next
        return next
    }

    fun snap(key: String, value: Float) {
        smoothValues[key] = value
    }

    /** Starts a ripple in [rect] at the click point. */
    fun press(rect: Rect, x: Int, y: Int, color: Int = 0xFFFFFF) {
        presses.removeAll { it.rect == rect }
        presses += Press(rect, x, y, System.currentTimeMillis(), color and 0xFFFFFF, pressLayer)
        if (presses.size > 8) presses.removeAt(0)
    }

    /** 1 right after [rect] was clicked, easing to 0 (for a quick "pressed" inset). */
    fun pressAmount(rect: Rect): Float {
        val p = presses.lastOrNull { it.rect == rect } ?: return 0f
        val t = (System.currentTimeMillis() - p.at) / FLASH_MS.toFloat()
        return if (t >= 1f) 0f else 1f - Draw.easeOutCubic(t)
    }

    /** Draws active ripples and press flashes, each clipped to the target it belongs to. */
    fun drawPresses(g: GuiGraphicsExtractor, layer: Int) {
        if (presses.isEmpty()) return
        val now = System.currentTimeMillis()
        presses.removeAll { now - it.at > RIPPLE_MS }
        for (p in presses) {
            if (p.layer != layer) continue
            val raw = (now - p.at) / RIPPLE_MS.toFloat()
            val t = Draw.easeOutCubic(raw)
            val r = p.rect
            // Radius reaches the farthest corner so the ripple fills the whole target.
            val dx = maxOf(p.x - r.x, r.right - p.x).toFloat()
            val dy = maxOf(p.y - r.y, r.bottom - p.y).toFloat()
            val radius = (sqrt(dx * dx + dy * dy) * t).toInt().coerceAtLeast(2)
            val alpha = ((1f - raw) * 70).toInt().coerceIn(0, 255)
            disc(g, p.x, p.y, radius, r, RareTheme.withAlpha(p.color, alpha))
            val flash = (now - p.at) / FLASH_MS.toFloat()
            if (flash < 1f) {
                Draw.routline(g, r.x, r.y, r.w, r.h, RareTheme.withAlpha(0xFFFFFF, ((1f - flash) * 120).toInt()))
            }
        }
    }

    /** Filled circle as horizontal spans, clipped to [clip]. */
    private fun disc(g: GuiGraphicsExtractor, cx: Int, cy: Int, radius: Int, clip: Rect, color: Int) {
        val top = maxOf(cy - radius, clip.y)
        val bottom = minOf(cy + radius, clip.bottom - 1)
        for (y in top..bottom) {
            val dy = (y - cy).toFloat()
            val half = sqrt((radius * radius - dy * dy).coerceAtLeast(0f)).toInt()
            val x0 = maxOf(cx - half, clip.x)
            val x1 = minOf(cx + half + 1, clip.right)
            if (x1 > x0) g.fill(x0, y, x1, y + 1, color)
        }
    }

    /**
     * Staggered entrance: 0..1 progress for item [index] of a list that appeared at [sinceMs]
     * (System.currentTimeMillis). Each item starts [staggerMs] after the previous one.
     */
    fun appear(sinceMs: Long, index: Int, staggerMs: Long = 22L, durationMs: Float = 240f): Float {
        if (sinceMs == 0L) return 1f
        val local = System.currentTimeMillis() - sinceMs - index.coerceAtMost(14) * staggerMs
        return Draw.easeOutCubic(local / durationMs)
    }
}
