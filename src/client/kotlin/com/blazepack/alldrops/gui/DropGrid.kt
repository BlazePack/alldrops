package com.blazepack.alldrops.gui

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.catalog.DropEntry
import com.blazepack.alldrops.catalog.DropOdds
import com.blazepack.alldrops.core.DropSortFields
import com.blazepack.alldrops.core.DropSorter
import com.blazepack.alldrops.core.ModifierStatus
import com.blazepack.alldrops.core.Rarity
import com.blazepack.alldrops.core.SortSpec
import com.blazepack.alldrops.gui.layout.Flow
import com.blazepack.alldrops.gui.layout.Grid
import com.blazepack.alldrops.gui.layout.Rect
import com.blazepack.alldrops.gui.layout.ScrollState
import com.blazepack.alldrops.gui.pages.PageContext
import com.blazepack.alldrops.gui.pages.PageKey
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.Motion
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore
import com.blazepack.alldrops.progress.SettingsStore
import com.blazepack.alldrops.rates.DropRates

/**
 * Filtered + sorted drop list with a cache. The list is rebuilt only when its inputs change
 * (source, filter, sort, progress / price / catalog revisions); before, every page re-sorted
 * the whole catalog several times per frame.
 */
class DropListModel(private val source: () -> List<DropEntry>) {
    var missingOnly = false
    private var cacheKey: List<Any?>? = null
    private var cached: List<DropEntry> = emptyList()

    val spec: SortSpec get() = SettingsStore.settings.sortSpec

    fun items(sourceKey: Any?): List<DropEntry> {
        val key = listOf(sourceKey, spec, missingOnly, ProgressStore.revision, PriceStore.revision, DropCatalog.entryCount())
        if (key != cacheKey) {
            val base = source()
            val filtered = if (missingOnly) base.filter { !ProgressStore.isObtained(it.safeId) } else base
            cached = DropSorter.sort(filtered, spec, ::sortFields)
            cacheKey = key
        }
        return cached
    }

    fun setSort(newSpec: SortSpec) = SettingsStore.setSort(newSpec)

    /** Shared keyboard handling for sort/filter. @return true if handled */
    fun handleKey(key: PageKey, onChange: () -> Unit): Boolean {
        when (key) {
            PageKey.SORT_NEXT -> setSort(spec.nextKey())
            PageKey.SORT_PREVIOUS -> setSort(spec.previousKey())
            PageKey.SORT_REVERSE -> setSort(spec.reversed())
            PageKey.TOGGLE_MISSING -> missingOnly = !missingOnly
            else -> return false
        }
        onChange()
        return true
    }

    companion object {
        fun sortFields(e: DropEntry): DropSortFields {
            val progress = ProgressStore.get(e.safeId)
            return DropSortFields(
                name = e.safeName,
                rarity = Rarity.parse(e.safeRarity),
                price = PriceStore.get(e.safeId).takeIf { it > 0 },
                count = progress?.count ?: 0,
                obtainedAt = progress?.at,
                catalogIndex = DropCatalog.indexOf(e.safeId),
            )
        }
    }
}

/**
 * Drop grid widgets shared by Overview and the category pages: the sort/filter toolbar,
 * responsive card grid, card drawing and the hover tooltip.
 */
object DropGrid {
    const val MIN_CARD_W = 88
    const val CARD_H = 74
    const val GAP = 6
    private const val PAD_X = 3
    private const val PAD_Y = 4
    private const val CHIP_H = 14

    /**
     * Toolbar: [Sort: Price ↓] [⇅] [Missing only]. Left-click the sort chip for the next key,
     * right-click for the previous one. Wraps onto a second row in narrow windows.
     * @return height used
     */
    fun toolbar(ctx: PageContext, x: Int, y: Int, w: Int, model: DropListModel, onChange: () -> Unit): Int {
        val font = ctx.font
        val spec = model.spec
        val sortLabel = "Sort: ${spec.key.label}"
        val dirLabel = spec.direction.arrow
        val missLabel = if (model.missingOnly) "Missing only" else "All items"
        val labels = listOf(sortLabel, dirLabel, missLabel)
        val rects = Flow.layout(labels.map { font.width(it) + 10 }, x, y, w, CHIP_H)

        chip(ctx, rects[0], sortLabel, true, RareTheme.purple)
        ctx.hits.add(rects[0]) { button ->
            model.setSort(if (button == 1) spec.previousKey() else spec.nextKey())
            onChange()
            true
        }
        if (ctx.hovered(rects[0])) {
            ctx.tooltip = listOf(
                "Sort by ${spec.key.label}" to RareTheme.text,
                "Left-click: next · Right-click: previous" to RareTheme.textMuted,
                "Keys: S / Shift+S, R to reverse" to RareTheme.textMuted,
            )
        }

        chip(ctx, rects[1], dirLabel, false, RareTheme.purple)
        ctx.hits.add(rects[1]) { _ ->
            model.setSort(spec.reversed())
            onChange()
            true
        }
        if (ctx.hovered(rects[1])) {
            ctx.tooltip = listOf(
                (if (spec.direction.name == "ASCENDING") "Ascending" else "Descending") to RareTheme.text,
                "Click or press R to reverse" to RareTheme.textMuted,
            )
        }

        chip(ctx, rects[2], missLabel, model.missingOnly, RareTheme.orange)
        ctx.hits.add(rects[2]) { _ ->
            model.missingOnly = !model.missingOnly
            onChange()
            true
        }
        if (ctx.hovered(rects[2])) ctx.tooltip = listOf("Show only drops you still need (M)" to RareTheme.text)

        return Flow.height(rects, y)
    }

    fun chip(ctx: PageContext, r: Rect, label: String, active: Boolean, accent: Int = RareTheme.purple) {
        val h = Motion.hover("chip:${r.x}:${r.y}:$label", ctx.hovered(r))
        val a = Motion.hover("chip-active:$label:${accent}", active, 160f)
        val press = Motion.pressAmount(r)
        val idle = Draw.lerpColor(RareTheme.bgRaised, RareTheme.bgHover, h)
        val fill = Draw.lerpColor(idle, RareTheme.withAlpha(accent and 0xFFFFFF, 60), a)
        val border = Draw.lerpColor(RareTheme.border, accent, maxOf(h, a))
        if (h > 0f) Draw.rfill(ctx.g, r.x - 1, r.y - 1, r.w + 2, r.h + 2, RareTheme.withAlpha(accent and 0xFFFFFF, (28 * h).toInt()))
        Draw.panel(ctx.g, r.x, r.y, r.w, r.h, Draw.lerpColor(fill, RareTheme.withAlpha(0x000000, 255), press * 0.25f), border)
        // Accent underline grows out from the centre on hover.
        val lineW = ((r.w - 6) * maxOf(h, a)).toInt()
        if (lineW > 0) ctx.g.fill(r.centerX - lineW / 2, r.bottom - 2, r.centerX - lineW / 2 + lineW, r.bottom - 1, RareTheme.withAlpha(accent and 0xFFFFFF, 200))
        Draw.textFit(ctx.g, ctx.font, label, r.x + 5, r.y + 3 + if (press > 0.5f) 1 else 0, r.w - 8, Draw.lerpColor(RareTheme.textMuted, RareTheme.text, maxOf(h, a)))
    }

    /** Animated push button: hover glow + fill fade, press darkens and nudges the label down a pixel. */
    fun button(ctx: PageContext, r: Rect, label: String, accent: Int, key: String = label) {
        val h = Motion.hover("btn:$key", ctx.hovered(r))
        val press = Motion.pressAmount(r)
        val g = ctx.g
        if (h > 0f) Draw.rfill(g, r.x - 2, r.y - 2, r.w + 4, r.h + 4, RareTheme.withAlpha(accent and 0xFFFFFF, (34 * h).toInt()))
        val fill = Draw.lerpColor(Draw.lerpColor(RareTheme.bgPanel, RareTheme.bgHover, h), RareTheme.withAlpha(0x000000, 255), press * 0.3f)
        Draw.panel(g, r.x, r.y, r.w, r.h, fill, Draw.lerpColor(RareTheme.withAlpha(accent and 0xFFFFFF, 170), accent, h))
        Draw.centeredFit(g, ctx.font, label, r.centerX, r.y + (r.h - 8) / 2 + if (press > 0.5f) 1 else 0, r.w - 8, RareTheme.text)
    }

    /**
     * Scrollable card grid in [area]. Right-click a card to toggle it obtained manually.
     * Cards rise and fade in one after another when [appearSince] (epoch ms) is recent.
     */
    fun grid(ctx: PageContext, area: Rect, items: List<DropEntry>, scroll: ScrollState, appearSince: Long = 0L) {
        val g = ctx.g
        // Cards are inset a little from the clip area so a hovered card's lift and glow stay visible
        // instead of being cut off at the top and sides.
        val grid = Grid.fit(area.w - 2 * PAD_X, MIN_CARD_W, CARD_H, GAP)
        scroll.update(grid.contentHeight(items.size) + 2 * PAD_Y, area.h)

        if (items.isEmpty()) {
            Draw.centered(g, ctx.font, "Nothing to show — try \"All items\"", area.centerX, area.y + 20, RareTheme.textMuted)
            return
        }

        // Only visit visible rows: O(visible) per frame instead of O(n).
        val rowH = CARD_H + GAP
        val firstRow = ((scroll.offset - PAD_Y) / rowH).coerceAtLeast(0)
        val lastRow = ((scroll.offset + area.h) / rowH).coerceAtMost(grid.rows(items.size) - 1)
        g.enableScissor(area.x, area.y, area.right, area.bottom)
        for (row in firstRow..lastRow) {
            for (col in 0 until grid.cols) {
                val i = row * grid.cols + col
                if (i >= items.size) break
                val entry = items[i]
                val cell = grid.cell(i, area.x + PAD_X, area.y + PAD_Y - scroll.offset)
                val hovered = ctx.hovered(cell, area)
                val appear = Motion.appear(appearSince, (row - firstRow) * grid.cols + col)
                if (appear < 1f) {
                    val shifted = Rect(cell.x, cell.y + ((1f - appear) * 10).toInt(), cell.w, cell.h)
                    card(ctx, entry, shifted, false)
                    g.fill(shifted.x - 2, shifted.y - 2, shifted.right + 2, shifted.bottom + 4, RareTheme.withAlpha(0x151622, ((1f - appear) * 255).toInt()))
                } else {
                    card(ctx, entry, cell, hovered)
                }
                ctx.hits.add(cell, area) { button ->
                    when (button) {
                        0 -> { ctx.openDetail(entry, cell); true }
                        1 -> { ProgressStore.toggleManual(entry.safeId); true }
                        else -> false
                    }
                }
                if (hovered) ctx.tooltip = tooltipFor(entry)
            }
        }
        g.disableScissor()
        scrollbar(ctx, area, scroll)
    }

    fun scrollbar(ctx: PageContext, area: Rect, scroll: ScrollState) {
        if (scroll.max <= 0) return
        val trackH = area.h
        val thumbH = (trackH * trackH / (trackH + scroll.max)).coerceAtLeast(12)
        val thumbY = area.y + ((trackH - thumbH) * scroll.offset / scroll.max)
        ctx.g.fill(area.right - 2, area.y, area.right, area.bottom, RareTheme.withAlpha(0x2E3148, 160))
        ctx.g.fill(area.right - 2, thumbY, area.right, thumbY + thumbH, RareTheme.purple)
    }

    private fun card(ctx: PageContext, entry: DropEntry, r: Rect, hovered: Boolean) {
        val g = ctx.g
        val font = ctx.font
        val obtained = ProgressStore.isObtained(entry.safeId)
        val accent = RareTheme.categoryAccent(entry.safeCategory)
        val rarityColor = RareTheme.rarityColor(entry.safeRarity)
        val h = Motion.hover("card:${entry.safeId}", hovered)
        val press = Motion.pressAmount(r)
        val lift = Math.round(h * 2f - press * 2f)
        val y = r.y - lift
        // Soft accent glow behind the card while hovered.
        if (h > 0f) {
            Draw.rfill(g, r.x - 3, y - 3, r.w + 6, r.h + 6, RareTheme.withAlpha(accent and 0xFFFFFF, (16 * h).toInt()))
            Draw.rfill(g, r.x - 2, y - 2, r.w + 4, r.h + 4, RareTheme.withAlpha(accent and 0xFFFFFF, (26 * h).toInt()))
        }

        val base = if (obtained) RareTheme.bgCard else RareTheme.bgCardDim
        val border = Draw.lerpColor(if (obtained) RareTheme.withAlpha(accent and 0xFFFFFF, 200) else RareTheme.border, accent, h)
        Draw.card(g, r.x, y, r.w, r.h, Draw.lerpColor(base, RareTheme.bgHover, h * 0.8f), border)
        // Icon slot: a recessed rounded square behind the icon.
        val slot = 26
        Draw.rfill(g, r.centerX - slot / 2, y + 5, slot, slot, RareTheme.withAlpha(0x000000, 70))
        Draw.routline(g, r.centerX - slot / 2, y + 5, slot, slot, RareTheme.withAlpha(rarityColor and 0xFFFFFF, if (obtained) 140 else 60))
        // The icon bobs up a pixel more than the card on hover.
        ItemIcons.draw(g, entry.safeId, entry.safeCategory, r.centerX - 8, y + 10 - Math.round(h), 16)

        Draw.centeredFit(g, font, entry.safeName, r.centerX, y + 35, r.w - 8, if (obtained) RareTheme.text else RareTheme.textMuted)
        val price = PriceStore.get(entry.safeId)
        Draw.centeredFit(
            g, font,
            if (price > 0) PriceStore.format(price) else Rarity.parse(entry.safeRarity).label,
            r.centerX, y + 46, r.w - 8,
            if (price > 0) RareTheme.gold else rarityColor,
        )
        if (obtained) {
            val count = ProgressStore.get(entry.safeId)?.count ?: 1
            val label = "✔ ${count}x"
            val bw = font.width(label) + 10
            Draw.rfill(g, r.centerX - bw / 2, y + r.h - 15, bw, 11, RareTheme.withAlpha(0x5CFF9A, 45))
            Draw.centered(g, font, label, r.centerX, y + r.h - 13, RareTheme.green)
        } else {
            Draw.centered(g, font, "Missing", r.centerX, y + r.h - 13, RareTheme.textDim)
        }
        // Rarity strip along the bottom edge.
        g.fill(r.x + 3, y + r.h - 2, r.right - 3, y + r.h - 1, RareTheme.withAlpha(rarityColor and 0xFFFFFF, if (obtained) 220 else 110))
        // Badge (top-right) while a live modifier helps: "×3" / "▲" boost (gold), "LIVE" event window open (green).
        DropRates.badge(entry)?.let { badge ->
            val hex = if (badge.kind == DropRates.BadgeKind.LIVE) 0x5CFF9A else 0xFFD36B
            val bw = font.width(badge.text) + 6
            val bx = r.right - bw - 3
            Draw.rfill(g, bx, y + 3, bw, 11, RareTheme.withAlpha(hex, 60))
            Draw.routline(g, bx, y + 3, bw, 11, RareTheme.withAlpha(hex, 160))
            Draw.text(g, font, badge.text, bx + 3, y + 5, RareTheme.rgb(hex))
        }
    }

    fun tooltipFor(entry: DropEntry): List<Pair<String, Int>> {
        val lines = mutableListOf<Pair<String, Int>>()
        val rarity = Rarity.parse(entry.safeRarity)
        lines += entry.safeName to RareTheme.rarityColor(entry.safeRarity)
        lines += "${rarity.label} · ${DropCatalog.label(entry.safeCategory)} · ${entry.safeSubgroup}" to RareTheme.textMuted
        if (entry.safeSources.isNotEmpty()) lines += "From: ${entry.safeSources.joinToString(", ")}" to RareTheme.textMuted
        val price = PriceStore.get(entry.safeId)
        lines += (if (price > 0) "Price: ${PriceStore.format(price)}" else "Price: unknown") to RareTheme.gold
        DropOdds.get(entry.safeId)?.let { lines += "Base odds: ${it.label} per ${it.per}" to RareTheme.cyan }
        DropRates.applied(entry).filter { it.status == ModifierStatus.ACTIVE }.forEach { m ->
            val text = if (m.gates) "● Obtainable now: ${m.def.title}" else "▲ ${m.def.title}" + (m.multiplier?.let { " (${if (it % 1.0 == 0.0) it.toInt() else it}x)" } ?: "") +
                (if (m.partialSources != null) " (some sources)" else "")
            lines += text to if (m.gates) RareTheme.green else RareTheme.gold
        }
        val progress = ProgressStore.get(entry.safeId)
        lines += if (progress != null) "Obtained ${progress.count}x" to RareTheme.green else "Not obtained yet" to RareTheme.orange
        lines += "Click for details · right-click to toggle obtained" to RareTheme.textDim
        entry.notes?.takeIf { it.isNotBlank() }?.let { lines += it to RareTheme.textDim }
        return lines
    }
}
