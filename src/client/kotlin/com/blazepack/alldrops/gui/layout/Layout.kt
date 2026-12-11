package com.blazepack.alldrops.gui.layout

/** Integer GUI-space rectangle. All layout math goes through this so render and input agree. */
data class Rect(val x: Int, val y: Int, val w: Int, val h: Int) {
    val right: Int get() = x + w
    val bottom: Int get() = y + h
    val centerX: Int get() = x + w / 2

    fun contains(mx: Double, my: Double): Boolean = w > 0 && h > 0 && mx >= x && mx < right && my >= y && my < bottom

    fun intersect(o: Rect): Rect? {
        val nx = maxOf(x, o.x)
        val ny = maxOf(y, o.y)
        val nr = minOf(right, o.right)
        val nb = minOf(bottom, o.bottom)
        return if (nr > nx && nb > ny) Rect(nx, ny, nr - nx, nb - ny) else null
    }

    fun inset(px: Int): Rect = Rect(x + px, y + px, (w - 2 * px).coerceAtLeast(0), (h - 2 * px).coerceAtLeast(0))

    /** Remaining area below [top] (absolute y). */
    fun below(top: Int): Rect = Rect(x, top, w, (bottom - top).coerceAtLeast(0))
}

/** Left-to-right flow that wraps to new rows instead of overflowing (used for chip rows). */
object Flow {
    fun layout(widths: List<Int>, x: Int, y: Int, maxW: Int, rowH: Int, gapX: Int = 4, gapY: Int = 3): List<Rect> {
        val out = ArrayList<Rect>(widths.size)
        var cx = x
        var cy = y
        for (w in widths) {
            val cw = w.coerceAtMost(maxW)
            if (cx > x && cx + cw > x + maxW) {
                cx = x
                cy += rowH + gapY
            }
            out += Rect(cx, cy, cw, rowH)
            cx += cw + gapX
        }
        return out
    }

    fun height(rects: List<Rect>, y: Int): Int = if (rects.isEmpty()) 0 else rects.maxOf { it.bottom } - y
}

/** Responsive card grid: as many columns as fit, cards stretched to use the full width. */
data class Grid(val cols: Int, val cellW: Int, val cellH: Int, val gap: Int) {
    fun rows(count: Int): Int = if (count <= 0) 0 else (count + cols - 1) / cols
    fun contentHeight(count: Int): Int = (rows(count) * (cellH + gap) - gap).coerceAtLeast(0)
    fun cell(index: Int, originX: Int, originY: Int): Rect =
        Rect(originX + (index % cols) * (cellW + gap), originY + (index / cols) * (cellH + gap), cellW, cellH)

    companion object {
        fun fit(width: Int, minCellW: Int, cellH: Int, gap: Int, maxCellW: Int = minCellW * 2): Grid {
            val cols = ((width + gap) / (minCellW + gap)).coerceAtLeast(1)
            val cellW = ((width - gap * (cols - 1)) / cols).coerceIn(minOf(minCellW, width), maxCellW)
            return Grid(cols, cellW, cellH, gap)
        }
    }
}

/** Vertical scroll offset clamped to the last known content size. */
class ScrollState(private val step: Int = 18) {
    var offset = 0
        private set
    var max = 0
        private set
    var viewport = 0
        private set

    fun update(contentH: Int, viewH: Int) {
        viewport = viewH
        max = (contentH - viewH).coerceAtLeast(0)
        offset = offset.coerceIn(0, max)
    }

    fun wheel(amount: Double) = scrollBy(-(amount * step).toInt())
    fun page(dir: Int) = scrollBy(dir * (viewport - step).coerceAtLeast(step))
    fun scrollBy(dy: Int) { offset = (offset + dy).coerceIn(0, max) }
    fun home() { offset = 0 }
    fun end() { offset = max }
    fun reset() { offset = 0 }
}

/**
 * Click targets recorded while rendering. Input is resolved against exactly what was drawn
 * last frame, so hit boxes can never drift from the visuals (the old code recomputed every
 * layout a second time in each click handler).
 */
class HitMap {
    private class Region(val rect: Rect, val handler: (button: Int) -> Boolean)

    private val regions = ArrayList<Region>()

    fun clear() = regions.clear()

    /** Registers [rect] clipped to [clip]; invisible (fully clipped) targets are skipped. */
    fun add(rect: Rect, clip: Rect? = null, handler: (button: Int) -> Boolean) {
        val visible = if (clip == null) rect else rect.intersect(clip) ?: return
        regions += Region(visible, handler)
    }

    fun click(mx: Double, my: Double, button: Int): Boolean {
        for (i in regions.indices.reversed()) {
            val r = regions[i]
            if (r.rect.contains(mx, my) && r.handler(button)) return true
        }
        return false
    }
}
