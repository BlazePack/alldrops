package com.blazepack.alldrops.gui

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.catalog.DropEntry
import com.blazepack.alldrops.catalog.DropOdds
import com.blazepack.alldrops.core.AcquisitionEntry
import com.blazepack.alldrops.core.AcquisitionGroups
import com.blazepack.alldrops.core.AcquisitionView
import com.blazepack.alldrops.core.DropModifiers
import com.blazepack.alldrops.core.ModifierStatus
import com.blazepack.alldrops.core.Rarity
import com.blazepack.alldrops.gui.layout.HitMap
import com.blazepack.alldrops.gui.model.Item3D
import com.blazepack.alldrops.gui.layout.Rect
import com.blazepack.alldrops.gui.layout.ScrollState
import com.blazepack.alldrops.gui.pages.PageContext
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.Motion
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.PriceSource
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore
import com.blazepack.alldrops.progress.SettingsStore
import com.blazepack.alldrops.rates.DropRates
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Expanded item view, two columns:
 * - left: the item, large and slowly spinning, with its name, rarity and the collection toggle;
 * - right: exactly four sections, Market Price, How to Get It, Drop Rates and Acquisition History.
 *
 * Opening grows the clicked card into the panel while the icon travels to the left column and
 * grows; closing plays it in reverse. Everything shown is real data: the live price quote, the
 * catalog's sources and odds, live drop-rate modifiers and the player's own history records.
 */
class DetailView {
    private sealed interface Line
    private data class Section(val title: String) : Line
    private data class TextLine(val text: String, val color: Int, val indent: Int = 0) : Line
    private data class RecordLine(val date: String, val source: String, val extra: String?, val indent: Int = 0) : Line
    private data class GroupLine(val key: String, val label: String, val count: Int, val share: Float, val color: Int, val expanded: Boolean) : Line
    private data class MoreLine(val groupKey: String, val remaining: Int) : Line
    private data object Gap : Line

    private var entry: DropEntry? = null
    private var from = Rect(0, 0, 0, 0)
    private var startNanos = 0L
    private var closing = false
    private var closeAngle = 0f
    private val scroll = ScrollState(step = 11)
    private var body = Rect(0, 0, 0, 0)
    private val expanded = HashSet<String>()
    private val shownPerGroup = HashMap<String, Int>()
    private val dateFmt = DateTimeFormatter.ofPattern("MMM d yyyy, HH:mm").withZone(ZoneId.systemDefault())
    private val dayFmt = DateTimeFormatter.ofPattern("MMM d yyyy").withZone(ZoneId.systemDefault())

    private var viewKey: List<Any?>? = null
    private var view: AcquisitionView? = null

    val isOpen: Boolean get() = entry != null

    fun open(e: DropEntry, fromRect: Rect) {
        entry = e
        from = fromRect
        startNanos = System.nanoTime()
        closing = false
        scroll.reset()
        expanded.clear()
        shownPerGroup.clear()
        viewKey = null
        Item3D.refresh()
    }

    fun close() {
        if (entry == null || closing) return
        // Reverse from wherever the opening animation currently is; the spin unwinds to face front.
        val p = progress()
        closeAngle = normalise(spinAngle())
        closing = true
        startNanos = System.nanoTime() - ((1f - p) * CLOSE_MS * 1_000_000).toLong()
    }

    private fun elapsedMs() = (System.nanoTime() - startNanos) / 1_000_000f

    /** 0 = collapsed into the card, 1 = fully open. */
    private fun progress(): Float =
        if (closing) 1f - (elapsedMs() / CLOSE_MS).coerceIn(0f, 1f) else (elapsedMs() / OPEN_MS).coerceIn(0f, 1f)

    /** Spin starts facing front when the panel has opened, one turn every [SPIN_MS]. */
    private fun spinAngle(): Float = ((elapsedMs() - OPEN_MS).coerceAtLeast(0f) / SPIN_MS) * (2f * PI.toFloat())

    private fun normalise(a: Float): Float {
        val turn = 2f * PI.toFloat()
        var x = a % turn
        if (x > PI) x -= turn
        return x
    }

    fun scrolled(mx: Double, my: Double, amount: Double): Boolean {
        if (!isOpen) return false
        if (body.contains(mx, my)) scroll.wheel(amount)
        return true
    }

    /** Panel, left column and the icon's final box for a screen size. */
    private data class Frame(val panel: Rect, val left: Rect, val right: Rect, val iconSize: Int, val iconCx: Int, val iconCy: Int)

    private fun frame(screenW: Int, screenH: Int): Frame {
        val tw = (screenW * 0.72f).toInt().coerceAtLeast(320).coerceAtMost(screenW - 16)
        val th = (screenH * 0.72f).toInt().coerceAtLeast(230).coerceAtMost(screenH - 16)
        val panel = Rect((screenW - tw) / 2, (screenH - th) / 2, tw, th)
        val leftW = (tw * 0.34f).toInt().coerceIn(104, 210)
        val left = Rect(panel.x + 8, panel.y + 8, leftW, panel.h - 16)
        val right = Rect(left.right + 10, panel.y + 10, panel.right - left.right - 22, panel.h - 20)
        // The icon takes what is left above the name block and the button; 64px textures stay crisp at 48/64/80/96.
        val room = minOf(left.w - 20, left.h - 96)
        val iconSize = listOf(96, 80, 64, 48, 32).firstOrNull { it <= room } ?: 32
        val iconCy = left.y + 14 + (room.coerceAtLeast(iconSize)) / 2
        return Frame(panel, left, right, iconSize, left.centerX, iconCy)
    }

    fun render(g: GuiGraphicsExtractor, font: Font, screenW: Int, screenH: Int, mouseX: Int, mouseY: Int, hits: HitMap) {
        val e = entry ?: return
        val raw = progress()
        if (closing && raw <= 0f) {
            entry = null
            return
        }
        val t = if (closing) Draw.easeInOutCubic(raw) else Draw.easeOutCubic(raw)
        val f = frame(screenW, screenH)
        val target = f.panel
        val r = Rect(lerp(from.x, target.x, t), lerp(from.y, target.y, t), lerp(from.w, target.w, t), lerp(from.h, target.h, t))

        // Overlay + click-outside-to-close (registered first so the panel sits above it).
        g.fill(0, 0, screenW, screenH, RareTheme.withAlpha(0x05060B, (150 * t).toInt()))
        hits.add(Rect(0, 0, screenW, screenH), ripple = false) { _ -> close(); true }
        hits.add(r, ripple = false) { _ -> true }

        val rarityColor = RareTheme.rarityColor(e.safeRarity)
        Draw.shadow(g, r.x, r.y, r.w, r.h, 110)
        Draw.panel(g, r.x, r.y, r.w, r.h, RareTheme.bgPanel, Draw.lerpColor(RareTheme.border, rarityColor, t))

        // Left column backdrop: a soft rarity-tinted stage for the item.
        if (t > 0.3f) {
            val a = ((t - 0.3f) / 0.7f).coerceIn(0f, 1f)
            val l = f.left
            Draw.rfill(g, l.x, l.y, l.w, l.h, RareTheme.withAlpha(0x000000, (70 * a).toInt()))
            Draw.vgradient(g, l.x + 1, l.y + 1, l.w - 2, l.h / 2, RareTheme.withAlpha(rarityColor and 0xFFFFFF, (40 * a).toInt()), RareTheme.withAlpha(rarityColor and 0xFFFFFF, 0))
        }

        // Icon travels from the card to the left column, growing 16 -> iconSize, then spins.
        val size = lerp(16, f.iconSize, t)
        val cx = lerp(from.centerX, f.iconCx, t)
        val cy = lerp(from.y + 18, f.iconCy, t)
        val angle = when {
            closing -> closeAngle * t
            raw < 1f -> 0f
            else -> spinAngle()
        }
        val bob = if (!closing && raw >= 1f) sin(elapsedMs() / 700.0).toFloat() * 2f else 0f
        if (t > 0.6f) shadowUnder(g, cx, f.iconCy + f.iconSize / 2 + 6, size, angle, rarityColor)
        spinningIcon(g, e, cx.toFloat(), cy + bob, size.toFloat(), angle)

        if (raw < 0.98f || closing) return // content appears once the panel has settled
        renderContent(g, font, e, f, mouseX, mouseY, hits)
        // Then the content fades in over ~180 ms (the icon stays put, it has already arrived).
        val fade = ((elapsedMs() - OPEN_MS) / 180f).coerceIn(0f, 1f)
        if (fade < 1f) {
            val cover = RareTheme.withAlpha(RareTheme.bgPanel and 0xFFFFFF, ((1f - Draw.easeOutCubic(fade)) * 255).toInt())
            g.fill(f.right.x - 4, f.panel.y + 2, f.panel.right - 2, f.panel.bottom - 2, cover)
            g.fill(f.left.x, f.iconCy + f.iconSize / 2 + 12, f.left.right, f.left.bottom, cover)
        }
    }

    /**
     * Y-axis spin of a flat item: the icon is drawn as thin vertical strips, each placed with a
     * little perspective (the near edge is taller), so it reads as a turning 3D object rather
     * than a squashed sprite. Past 90° the strips cross over and the back shows mirrored, as a
     * real dropped item does. Items without a bundled icon spin as a scaled vanilla item.
     */
    private fun spinningIcon(g: GuiGraphicsExtractor, e: DropEntry, cx: Float, cy: Float, size: Float, angle: Float) {
        // Real 3D model when the item's model is available (see Item3D); flat icon spin otherwise.
        if (SettingsStore.settings.itemModels3d) {
            val drawn = try {
                Item3D.stackFor(e.safeId)?.let { Item3D.draw(g, it, cx, cy, size, angle) } ?: false
            } catch (ex: Exception) {
                com.blazepack.alldrops.AllDropsClient.LOGGER.warn("3D item view failed for {}; using the flat icon", e.safeId, ex)
                SettingsStore.update { itemModels3d = false }
                false
            }
            if (drawn) return
        }
        val c = cos(angle)
        val s = sin(angle)
        if (!ItemIcons.hasBundled(e.safeId)) {
            val k = size / 16f
            g.pose().pushMatrix()
            g.pose().translate(cx, cy)
            g.pose().scale(k * Math.abs(c).coerceAtLeast(0.02f), k)
            g.item(ItemIcons.fallback(e.safeId, e.safeCategory), -8, -8)
            g.pose().popMatrix()
            return
        }
        val loc = ItemIcons.location(e.safeId)
        val half = size / 2f
        val strips = 32
        val src = 64 / strips
        fun depthScale(u: Float) = CAMERA / (CAMERA - u * s * DEPTH)
        fun x(u: Float) = u * c * half * depthScale(u)
        for (k in 0 until strips) {
            val u0 = -1f + 2f * k / strips
            val u1 = -1f + 2f * (k + 1) / strips
            val x0 = x(u0)
            val w = x(u1) - x0
            if (Math.abs(w) < 0.01f) continue
            val h = size * depthScale((u0 + u1) / 2f)
            g.pose().pushMatrix()
            // Always a positive scale (GUI quads may be culled when flipped); past 90° the strips
            // land in reverse order, which mirrors the image as the back turns into view.
            g.pose().translate(cx + minOf(x0, x0 + w), cy - h / 2f)
            g.pose().scale(Math.abs(w) / src, h / 64f)
            g.blit(RenderPipelines.GUI_TEXTURED, loc, 0, 0, (k * src).toFloat(), 0f, src, 64, src, 64, 64, 64)
            g.pose().popMatrix()
        }
    }

    /** Soft oval shadow that narrows as the item turns edge-on. */
    private fun shadowUnder(g: GuiGraphicsExtractor, cx: Int, y: Int, size: Int, angle: Float, tint: Int) {
        val w = (size * (0.35f + 0.45f * Math.abs(cos(angle)))).toInt()
        Draw.rfill(g, cx - w / 2, y, w, 4, RareTheme.withAlpha(0x000000, 70))
        Draw.rfill(g, cx - w / 2 + 3, y + 1, (w - 6).coerceAtLeast(2), 2, RareTheme.withAlpha(tint and 0xFFFFFF, 40))
    }

    private fun renderContent(g: GuiGraphicsExtractor, font: Font, e: DropEntry, f: Frame, mx: Int, my: Int, hits: HitMap) {
        val r = f.panel
        val rarity = Rarity.parse(e.safeRarity)
        val rarityColor = RareTheme.rarityColor(e.safeRarity)
        val ctx = PageContext(g, font, r, mx, my, hits)

        // Close button
        val closeBtn = Rect(r.right - 20, r.y + 6, 14, 14)
        val closeH = Motion.hover("detail:close", closeBtn.contains(mx.toDouble(), my.toDouble()))
        if (closeH > 0f) Draw.rfill(g, closeBtn.x - 1, closeBtn.y - 1, closeBtn.w + 2, closeBtn.h + 2, RareTheme.withAlpha(0xFF6B7A, (50 * closeH).toInt()))
        Draw.text(g, font, "✕", closeBtn.x + 4, closeBtn.y + 3, Draw.lerpColor(RareTheme.textMuted, RareTheme.red, closeH))
        hits.add(closeBtn) { _ -> close(); true }

        // ---- Left column: name, rarity, place in the catalog, collection status and toggle.
        val l = f.left
        var y = f.iconCy + f.iconSize / 2 + 14
        Draw.wrap(font, e.safeName, l.w - 10).take(2).forEach {
            Draw.centered(g, font, it, l.centerX, y, rarityColor)
            y += 10
        }
        Draw.centeredFit(g, font, rarity.label.uppercase(), l.centerX, y + 1, l.w - 10, rarityColor)
        y += 12
        Draw.centeredFit(g, font, "${DropCatalog.label(e.safeCategory)} › ${e.safeSubgroup}", l.centerX, y, l.w - 10, RareTheme.textDim)
        val progress = ProgressStore.get(e.safeId)
        val status = if (progress != null) "✔ Obtained ${progress.count}x" else "Not obtained yet"
        val sw = font.width(status) + 12
        val statusY = l.bottom - 44
        if (statusY > y + 10) {
            Draw.rfill(g, l.centerX - sw / 2, statusY, sw, 13, RareTheme.withAlpha(if (progress != null) 0x5CFF9A else 0xFFA94D, 40))
            Draw.centered(g, font, status, l.centerX, statusY + 3, if (progress != null) RareTheme.green else RareTheme.orange)
        }
        val obtained = progress != null
        val label = if (obtained) "Remove from collection" else "Mark as obtained"
        val btn = Rect(l.x + 6, l.bottom - 24, l.w - 12, 16)
        DropGrid.button(ctx, btn, label, if (obtained) RareTheme.orange else RareTheme.green, key = "detail:toggle")
        hits.add(btn) { b -> if (b == 0) { ProgressStore.toggleManual(e.safeId); true } else false }

        // ---- Right column: the four sections, scrolling if they don't fit.
        val right = Rect(f.right.x, f.right.y + 4, f.right.w - 14, f.right.h - 4)
        body = right
        val lines = ArrayList<Line>()
        marketPrice(font, e, right.w, lines)
        howToGet(font, e, right.w, lines)
        dropRates(font, e, right.w, lines)
        acquisitions(font, e, right.w, lines)

        val heights = lines.map(::heightOf)
        scroll.update(heights.sum(), right.h)
        g.enableScissor(right.x, right.y, right.right + 4, right.bottom)
        var ly = right.y - scroll.offset
        for ((i, line) in lines.withIndex()) {
            val h = heights[i]
            if (ly + h > right.y && ly < right.bottom) drawLine(ctx, line, right.x, ly, right.w, right)
            ly += h
        }
        g.disableScissor()
        DropGrid.scrollbar(PageContext(g, font, right, mx, my, hits), Rect(right.x, right.y, right.w + 6, right.h), scroll)
    }

    private fun heightOf(line: Line): Int = when (line) {
        is Section -> 16
        is Gap -> 6
        is GroupLine -> 14
        else -> 11
    }

    // ---------------------------------------------------------------- sections

    private fun wrapInto(font: Font, out: MutableList<Line>, text: String, color: Int, w: Int, indent: Int = 0) =
        Draw.wrap(font, text, w - indent).forEach { out += TextLine(it, color, indent) }

    /** 1. Market Price: the existing Bazaar / Auction House quote, nothing else. */
    private fun marketPrice(font: Font, e: DropEntry, w: Int, out: MutableList<Line>) {
        out += Section("Market Price")
        val q = PriceStore.quote(e.safeId)
        if (q == null) {
            wrapInto(font, out, "No market data: not sold on the Bazaar or Auction House, or no recent sales.", RareTheme.textMuted, w)
            return
        }
        out += TextLine("${PriceStore.format(q.value)} coins", RareTheme.gold)
        val detail = when (q.source) {
            PriceSource.BAZAAR -> listOfNotNull(
                q.instaSell?.let { "Insta-sell ${PriceStore.format(it)}" },
                q.instaBuy?.let { "Insta-buy ${PriceStore.format(it)}" },
            ).joinToString(" · ")
            PriceSource.AUCTION_SALES -> listOfNotNull(
                if (q.salesMin != null && q.salesMax != null) "Sales ${PriceStore.format(q.salesMin)} – ${PriceStore.format(q.salesMax)}" else null,
                q.salesVolume?.let { "${"%.1f".format(it)}/day" },
                q.lowestBin?.let { "Lowest BIN ${PriceStore.format(it)}" },
            ).joinToString(" · ")
            PriceSource.LOWEST_BIN -> "Cheapest listing right now; no sales data yet"
        }
        wrapInto(font, out, "${q.source.label} · updated ${PriceStore.ago(System.currentTimeMillis() - q.updatedAt)}", RareTheme.textMuted, w)
        if (detail.isNotBlank()) wrapInto(font, out, detail, RareTheme.textMuted, w)
    }

    /** 2. How to Get It: the catalog's sources only (chances move to Drop Rates). */
    private fun howToGet(font: Font, e: DropEntry, w: Int, out: MutableList<Line>) {
        out += Gap
        out += Section("How to Get It")
        val places = e.safeSources.map { CHANCE.replace(it, "").trim() }.filter { it.isNotEmpty() }.distinct()
        if (places.isEmpty()) {
            wrapInto(font, out, "• ${DropCatalog.label(e.safeCategory)} › ${e.safeSubgroup}", RareTheme.text, w)
        } else {
            places.take(8).forEach { wrapInto(font, out, "• $it", RareTheme.text, w) }
            if (places.size > 8) out += TextLine("…and ${places.size - 8} more", RareTheme.textDim)
        }
        if (e.safeDetect == "manual") wrapInto(font, out, "Not announced in chat: mark it with the button on the left.", RareTheme.textDim, w)
    }

    /** 3. Drop Rates: base chance (and per source when published), then modifiers in one or two lines each. */
    private fun dropRates(font: Font, e: DropEntry, w: Int, out: MutableList<Line>) {
        out += Gap
        out += Section("Drop Rates")
        val odds = DropOdds.get(e.safeId)
        val perSource = e.safeSources.mapNotNull { s ->
            CHANCE.find(s)?.let { m -> s.substring(0, m.range.first).trim() to m.groupValues[1] }
        }.distinct()
        when {
            odds != null -> wrapInto(font, out, "Base: ${oneIn(odds.oneIn.toDouble())} per ${odds.per}" + if (perSource.size > 1) " (best source)" else "", RareTheme.cyan, w)
            perSource.isEmpty() -> wrapInto(font, out, "Base drop chance: not published for this item.", RareTheme.textMuted, w)
        }
        if (perSource.size > 1 || (odds == null && perSource.isNotEmpty())) {
            perSource.take(6).forEach { (src, pct) -> wrapInto(font, out, "$src: $pct", RareTheme.textMuted, w, indent = 6) }
            if (perSource.size > 6) out += TextLine("…and ${perSource.size - 6} more sources", RareTheme.textDim, 6)
        }

        // The RNG meter is a guarantee system, not a drop-rate change; it is left out on purpose.
        val applied = DropRates.applied(e).filter { it.def.id != "rng_meter" }.sortedBy {
            when (it.status) { ModifierStatus.ACTIVE -> 0; ModifierStatus.UNKNOWN -> 1; ModifierStatus.INACTIVE -> 2; ModifierStatus.ALWAYS -> 3 }
        }
        for (m in applied) {
            val (mark, color) = when (m.status) {
                ModifierStatus.ACTIVE -> "●" to RareTheme.green
                ModifierStatus.INACTIVE -> "○" to RareTheme.textMuted
                ModifierStatus.UNKNOWN -> "?" to RareTheme.orange
                ModifierStatus.ALWAYS -> "◆" to RareTheme.cyan
            }
            val mult = m.multiplier?.let { " ×${trim(it)}" } ?: m.def.multiplierNote?.let { " ($it)" } ?: ""
            val tag = kindLabel(m.def.kind) + if (m.def.confidence == "confirmed") "" else ", wiki"
            wrapInto(font, out, "$mark ${m.def.title}$mult · $tag", color, w)
            val parts = buildList {
                if (m.status != ModifierStatus.ALWAYS) add(m.detail)
                if (m.gates) add("only obtainable while active")
                if (odds != null && m.multiplier != null) {
                    add((if (m.status == ModifierStatus.ACTIVE) "now " else "then ") + oneIn(DropModifiers.modifiedOneIn(odds.oneIn.toDouble(), m.multiplier!!)))
                }
                m.partialSources?.let { add("only from ${it.joinToString(", ")}") }
            }
            if (parts.isNotEmpty()) wrapInto(font, out, parts.joinToString(" · "), RareTheme.textMuted, w, indent = 9)
        }
        if (applied.isEmpty() && (odds != null || perSource.isNotEmpty())) out += TextLine("No known modifiers.", RareTheme.textDim)
    }

    /** 4. Acquisition History: records one by one, or grouped once there are many (see [AcquisitionGroups]). */
    private fun acquisitions(font: Font, e: DropEntry, w: Int, out: MutableList<Line>) {
        out += Gap
        val v = acquisitionView(e)
        val count = ProgressStore.get(e.safeId)?.count ?: 0
        val how = if (v.grouped) (if (v.mode == AcquisitionGroups.Mode.SESSION) " · by session" else " · by source") else ""
        out += Section("Acquisition History$how")
        if (v.records.isEmpty()) {
            if (count == 0) {
                out += TextLine("Not obtained yet.", RareTheme.textMuted)
            } else {
                wrapInto(font, out, "Obtained ${count}x, but none were recorded with a time and place (marked by hand, or before tracking).", RareTheme.textMuted, w)
            }
            return
        }
        if (!v.grouped) {
            v.records.forEach { out += record(it) }
        } else {
            val palette = listOf(RareTheme.cyan, RareTheme.purple, RareTheme.gold, RareTheme.green, RareTheme.orange, RareTheme.red)
            v.groups.forEachIndexed { i, grp ->
                val color = if (grp.key == AcquisitionGroups.UNKNOWN_KEY) RareTheme.textDim else palette[i % palette.size]
                val open = grp.key in expanded
                out += GroupLine(grp.key, grp.label, grp.count, grp.count.toFloat() / v.records.size, color, open)
                if (open) {
                    val limit = shownPerGroup[grp.key] ?: GROUP_PAGE
                    grp.records.take(limit).forEach { out += record(it, indent = 10) }
                    if (grp.count > limit) out += MoreLine(grp.key, grp.count - limit)
                }
            }
        }
        if (v.unrecorded > 0) wrapInto(font, out, "+${v.unrecorded} more with no time or place (marked by hand, or before tracking)", RareTheme.textDim, w)
    }

    private fun record(a: AcquisitionEntry, indent: Int = 0): RecordLine {
        val source = if (a.sourceKey.isBlank()) "Unknown (older entry)" else a.sourceLabel.ifBlank { AcquisitionGroups.UNKNOWN_LABEL }
        val extra = listOfNotNull(a.detail, methodLabel(a.method)).joinToString(" · ").ifBlank { null }
        return RecordLine(dateFmt.format(Instant.ofEpochMilli(a.at)), source, extra, indent)
    }

    /** Built from the history store once per change, not every frame (some items have thousands of rows). */
    private fun acquisitionView(e: DropEntry): AcquisitionView {
        val threshold = SettingsStore.settings.historyGroupThreshold.coerceAtLeast(1)
        val key = listOf(e.safeId, DropHistoryStore.revision, ProgressStore.revision, threshold)
        view?.takeIf { key == viewKey }?.let { return it }
        val rows = DropHistoryStore.forItem(e.safeId).map {
            AcquisitionEntry(
                sourceKey = it.sourceKey,
                sourceLabel = it.source.substringBefore(" · "),
                at = it.at,
                detail = it.source.substringAfter(" · ", "").ifBlank { null },
                method = it.method,
            )
        }
        val mode = AcquisitionGroups.modeFor(e.safeCategory)
        val prefix = if (e.safeCategory == "diana") "Diana event" else "Event"
        val built = AcquisitionGroups.build(
            rows, mode, threshold, ProgressStore.get(e.safeId)?.count ?: 0,
            sessionPrefix = prefix, dayLabel = { dayFmt.format(Instant.ofEpochMilli(it)) },
        )
        view = built
        viewKey = key
        return built
    }

    // ---------------------------------------------------------------- drawing

    private fun drawLine(ctx: PageContext, line: Line, x: Int, y: Int, w: Int, clip: Rect) {
        val g = ctx.g
        val font = ctx.font
        when (line) {
            is Section -> {
                Draw.text(g, font, line.title, x, y + 3, RareTheme.gold)
                val tx = x + font.width(line.title) + 6
                if (tx < x + w) g.fill(tx, y + 7, x + w, y + 8, RareTheme.withAlpha(0xFFD36B, 40))
            }
            is Gap -> Unit
            is TextLine -> if (line.text.isNotEmpty()) Draw.text(g, font, line.text, x + line.indent, y, line.color)
            is RecordLine -> {
                val dx = x + line.indent
                Draw.text(g, font, line.date, dx, y, RareTheme.text)
                val sx = dx + font.width(line.date) + 6
                val rest = " · " + line.source + (line.extra?.let { " · $it" } ?: "")
                Draw.textFit(g, font, rest.removePrefix(" · "), sx, y, x + w - sx, if (line.source.startsWith("Unknown")) RareTheme.textDim else RareTheme.textMuted)
            }
            is GroupLine -> {
                val row = Rect(x, y, w, 13)
                val h = Motion.hover("detail:group:${line.key}", ctx.hovered(row, clip))
                if (h > 0f) Draw.rfill(g, row.x - 2, row.y, row.w + 4, row.h, RareTheme.withAlpha(RareTheme.bgHover and 0xFFFFFF, (255 * h).toInt()))
                val arrow = if (line.expanded) "▾" else "▸"
                Draw.text(g, font, arrow, x, y + 3, line.color)
                val countText = "${line.count}"
                val cw = font.width(countText)
                val labelW = ((w - 24) * 0.5f).toInt()
                Draw.textFit(g, font, line.label, x + 10 + Math.round(h * 2f), y + 3, labelW - 4, RareTheme.text)
                val barX = x + 10 + labelW
                val barW = (w - labelW - cw - 20).coerceAtLeast(10)
                Draw.bar(g, barX, y + 5, barW, 5, line.share, line.color)
                Draw.text(g, font, countText, x + w - cw, y + 3, RareTheme.text)
                ctx.hits.add(row, clip) { b ->
                    if (b != 0) return@add false
                    if (!expanded.remove(line.key)) expanded += line.key
                    true
                }
            }
            is MoreLine -> {
                val text = "Show ${minOf(line.remaining, GROUP_PAGE)} more (${line.remaining} left)"
                val row = Rect(x + 10, y, font.width(text) + 4, 10)
                val h = Motion.hover("detail:more:${line.groupKey}", ctx.hovered(row, clip))
                Draw.text(g, font, text, x + 10, y, Draw.lerpColor(RareTheme.cyan, RareTheme.text, h))
                ctx.hits.add(row, clip) { b ->
                    if (b != 0) return@add false
                    shownPerGroup[line.groupKey] = (shownPerGroup[line.groupKey] ?: GROUP_PAGE) + GROUP_PAGE
                    true
                }
            }
        }
    }

    // ---------------------------------------------------------------- formatting

    private fun oneIn(n: Double): String {
        val pct = 100.0 / n
        val p = when {
            pct >= 1 -> "%.1f".format(pct)
            pct >= 0.01 -> "%.3f".format(pct)
            else -> "%.5f".format(pct)
        }.trimEnd('0').trimEnd('.')
        return "1 in ${"%,d".format(Math.round(n))} ($p%)"
    }

    private fun trim(d: Double) = if (d % 1.0 == 0.0) d.toInt().toString() else "%.2f".format(d).trimEnd('0').trimEnd('.')

    private fun kindLabel(kind: String?) = when (kind) {
        "permanent" -> "permanent"
        "temporary" -> "temporary"
        "event" -> "event"
        else -> "conditional"
    }

    private fun methodLabel(method: String): String? = when (method) {
        "reward_chest" -> "chest claim"
        "dungeon_chest" -> "RARE REWARD"
        "magic_find" -> "RARE DROP"
        "dye_wow" -> "WOW! dye"
        "rare_crop" -> "RARE CROP"
        "pet_drop" -> "PET DROP"
        else -> null
    }

    private fun lerp(a: Int, b: Int, t: Float) = (a + (b - a) * t).toInt()

    companion object {
        private const val OPEN_MS = 260f
        private const val CLOSE_MS = 200f
        private const val SPIN_MS = 6_000f
        private const val CAMERA = 4f
        private const val DEPTH = 1f
        /** Records shown per expanded group before "Show more". */
        private const val GROUP_PAGE = 50
        /** A trailing chance in a catalog source, e.g. "Revenant Horror (0.5%)". */
        private val CHANCE = Regex("""\s*\(([^()]*%[^()]*)\)\s*$""")
    }
}
