package com.blazepack.alldrops.gui

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.catalog.DropEntry
import com.blazepack.alldrops.core.ItemSearch
import com.blazepack.alldrops.gui.layout.HitMap
import com.blazepack.alldrops.gui.layout.Rect
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.Motion
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.ProgressStore
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import org.lwjgl.glfw.GLFW

/**
 * Global item search in the header. Searches the whole local catalog (every category) on each
 * keystroke via [ItemSearch], so it needs no network. Results drop down under the box; clicking
 * one (or Enter) opens that item's details view.
 *
 * Keys while focused: type to search, Backspace / Ctrl+Backspace, ↑/↓ to pick, Enter to open,
 * Esc to clear (a second Esc leaves the box). "/" or Ctrl+F focuses it from anywhere.
 */
class SearchBox(private val onOpen: (DropEntry, Rect) -> Unit) {
    var focused = false
        private set
    var query = ""
        private set

    private var results: List<DropEntry> = emptyList()
    private var totalMatches = 0
    private var selected = 0
    private var openedAt = 0L
    private var lastBox = Rect(0, 0, 0, 0)
    private var lastPanel: Rect? = null

    /** True while the dropdown is showing (the page under it gets no hover). */
    val dropdownOpen: Boolean get() = focused && query.isNotBlank()

    fun overDropdown(mx: Int, my: Int): Boolean = dropdownOpen && lastPanel?.contains(mx.toDouble(), my.toDouble()) == true

    fun contains(mx: Double, my: Double): Boolean =
        lastBox.contains(mx, my) || (dropdownOpen && lastPanel?.contains(mx, my) == true)

    fun focus() {
        if (!focused) openedAt = System.nanoTime()
        focused = true
    }

    fun blur() {
        focused = false
    }

    fun clear() {
        query = ""
        update()
    }

    /** The search bar itself, drawn in the header. */
    fun renderBox(g: GuiGraphicsExtractor, font: Font, box: Rect, mx: Int, my: Int, hits: HitMap) {
        lastBox = box
        val hover = box.contains(mx.toDouble(), my.toDouble())
        val hv = Motion.hover("search:box", hover || focused)
        val focusAmount = Motion.hover("search:focus", focused, 140f)
        val border = Draw.lerpColor(Draw.lerpColor(RareTheme.border, RareTheme.withAlpha(0xA875FF, 140), hv), RareTheme.purple, focusAmount)
        if (focusAmount > 0f) Draw.rfill(g, box.x - 2, box.y - 2, box.w + 4, box.h + 4, RareTheme.withAlpha(0xA875FF, (30 * focusAmount).toInt()))
        Draw.rfill(g, box.x, box.y, box.w, box.h, RareTheme.withAlpha(0x0B0C12, 230))
        Draw.routline(g, box.x, box.y, box.w, box.h, border)
        Draw.text(g, font, "⌕", box.x + 5, box.y + 4, if (focused) RareTheme.purple else RareTheme.textDim)
        val textX = box.x + 16
        val clearW = if (query.isNotEmpty()) 12 else 0
        val maxW = box.w - 16 - clearW - 6
        if (query.isEmpty()) {
            Draw.textFit(g, font, if (focused) "Type an item name…" else "Search all items  ( / )", textX, box.y + 4, maxW, RareTheme.textDim)
        } else {
            // Show the end of long queries, where the cursor is.
            var shown = query
            while (shown.isNotEmpty() && font.width(shown) > maxW) shown = shown.drop(1)
            Draw.text(g, font, shown, textX, box.y + 4, RareTheme.text)
            if (focused && (System.currentTimeMillis() / 500) % 2 == 0L) {
                val cx = textX + font.width(shown) + 1
                g.fill(cx, box.y + 3, cx + 1, box.y + box.h - 3, RareTheme.text)
            }
            val clear = Rect(box.right - clearW - 3, box.y + 2, clearW, box.h - 4)
            val ch = clear.contains(mx.toDouble(), my.toDouble())
            Draw.text(g, font, "✕", clear.x + 2, box.y + 4, if (ch) RareTheme.red else RareTheme.textMuted)
            hits.add(clear) { b -> if (b == 0) { clear(); focus(); true } else false }
        }
        hits.add(box, ripple = false) { b -> if (b == 0) { focus(); true } else false }
        if (focused && query.isEmpty()) {
            lastPanel = null
        }
    }

    /** The results dropdown, drawn above the page. */
    fun renderDropdown(g: GuiGraphicsExtractor, font: Font, screenW: Int, screenH: Int, mx: Int, my: Int, hits: HitMap) {
        if (!dropdownOpen) {
            lastPanel = null
            return
        }
        val rowH = 18
        val shownRows = results.size.coerceAtMost(MAX_ROWS)
        val footer = if (results.isEmpty() || totalMatches > shownRows) 14 else 4
        val fullH = shownRows * rowH + footer + 6
        val w = maxOf(lastBox.w, 240).coerceAtMost(screenW - 8)
        val x = (lastBox.x).coerceAtMost(screenW - w - 4)
        val t = Draw.easeOutCubic(((System.nanoTime() - openedAt) / 1_000_000f) / 140f)
        val h = (fullH * t).toInt().coerceAtLeast(1)
        val panel = Rect(x, lastBox.bottom + 3, w, h.coerceAtMost(screenH - lastBox.bottom - 6))
        lastPanel = panel

        Draw.shadow(g, panel.x, panel.y, panel.w, panel.h, 110)
        Draw.panel(g, panel.x, panel.y, panel.w, panel.h, RareTheme.bgPanel, RareTheme.withAlpha(0xA875FF, 150))
        hits.add(panel, ripple = false) { _ -> true } // swallow clicks on the panel background
        g.enableScissor(panel.x + 1, panel.y + 1, panel.right - 1, panel.bottom - 1)
        var y = panel.y + 3
        results.take(shownRows).forEachIndexed { i, e ->
            val row = Rect(panel.x + 3, y, panel.w - 6, rowH)
            val hover = row.contains(mx.toDouble(), my.toDouble())
            if (hover) selected = i
            if (i == selected) Draw.rfill(g, row.x, row.y, row.w, row.h, RareTheme.bgHover)
            ItemIcons.draw(g, e.safeId, e.safeCategory, row.x + 3, row.y + 1, 16)
            val obtained = ProgressStore.isObtained(e.safeId)
            val right = (if (obtained) "✔ " else "") + DropCatalog.label(e.safeCategory) + " › " + e.safeSubgroup
            val rightW = font.width(right).coerceAtMost(row.w / 2)
            Draw.textFit(g, font, e.safeName, row.x + 24, row.y + 5, row.w - 24 - rightW - 10, RareTheme.rarityColor(e.safeRarity))
            Draw.textFit(g, font, right, row.right - rightW - 4, row.y + 5, rightW, if (obtained) RareTheme.green else RareTheme.textDim)
            hits.add(row, panel) { b -> if (b == 0) { open(e, row); true } else false }
            y += rowH
        }
        when {
            results.isEmpty() -> Draw.text(g, font, "No items match \"${Draw.fit(font, query, panel.w - 110)}\"", panel.x + 8, y + 1, RareTheme.textMuted)
            totalMatches > shownRows -> Draw.text(g, font, "${totalMatches - shownRows} more, keep typing to narrow it down", panel.x + 8, y + 2, RareTheme.textDim)
        }
        g.disableScissor()
    }

    /** @return true if the key was used. */
    fun keyPressed(key: Int, ctrl: Boolean): Boolean {
        if (!focused) return false
        when (key) {
            GLFW.GLFW_KEY_ESCAPE -> if (query.isNotEmpty()) clear() else blur()
            GLFW.GLFW_KEY_BACKSPACE -> {
                query = if (ctrl) query.trimEnd().substringBeforeLast(' ', "").let { if (it.isEmpty()) "" else "$it " } else query.dropLast(1)
                update()
            }
            GLFW.GLFW_KEY_DOWN -> if (results.isNotEmpty()) selected = (selected + 1) % results.size.coerceAtMost(MAX_ROWS)
            GLFW.GLFW_KEY_UP -> if (results.isNotEmpty()) selected = (selected - 1 + results.size.coerceAtMost(MAX_ROWS)) % results.size.coerceAtMost(MAX_ROWS)
            GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> results.getOrNull(selected)?.let { open(it, lastBox) }
            GLFW.GLFW_KEY_TAB -> return false
            else -> Unit
        }
        return true // a focused text box owns the keyboard (no S/R/M shortcuts while typing)
    }

    fun charTyped(s: String): Boolean {
        if (!focused) return false
        if (query.length + s.length > 48) return true
        query += s
        update()
        return true
    }

    private fun open(e: DropEntry, from: Rect) {
        blur()
        onOpen(e, from)
    }

    private fun update() {
        val hits = index.search(query, limit = 200)
        totalMatches = hits.size
        results = hits.map { it.value }
        selected = 0
        if (query.isNotEmpty()) openedAt = openedAt.coerceAtMost(System.nanoTime())
    }

    companion object {
        private const val MAX_ROWS = 10

        /** Built once from the catalog; groups add category / subgroup words and floor codes ("f7", "m7"). */
        private val index: ItemSearch<DropEntry> by lazy {
            ItemSearch(
                DropCatalog.all().map { e ->
                    val groups = mutableListOf(DropCatalog.label(e.safeCategory), e.safeSubgroup)
                    Regex("""Floor (\d)""").find(e.safeSubgroup)?.let { m -> groups += "f${m.groupValues[1]} m${m.groupValues[1]}" }
                    ItemSearch.Doc(e, e.safeName, e.safeId, e.safeAliases, groups)
                },
            )
        }
    }
}
