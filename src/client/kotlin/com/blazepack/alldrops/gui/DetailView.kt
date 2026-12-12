package com.blazepack.alldrops.gui

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.catalog.DropEntry
import com.blazepack.alldrops.catalog.DropOdds
import com.blazepack.alldrops.core.AcquisitionBreakdown
import com.blazepack.alldrops.core.AcquisitionRecord
import com.blazepack.alldrops.core.DropModifiers
import com.blazepack.alldrops.core.ModifierStatus
import com.blazepack.alldrops.core.Rarity
import com.blazepack.alldrops.gui.layout.HitMap
import com.blazepack.alldrops.gui.layout.Rect
import com.blazepack.alldrops.gui.layout.ScrollState
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.Motion
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.PriceSource
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore
import com.blazepack.alldrops.rates.DropRates
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.GuiGraphicsExtractor
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Expanded item view. Opening grows the clicked card's rectangle into a panel covering ~65% of
 * the screen (ease-out), with the icon travelling from the card to the header and a dim overlay
 * fading in; closing plays the same motion in reverse back into the card.
 *
 * Everything shown comes from real data: catalog entry (sources, subgroup, detection),
 * NEU item meta (lore, wiki), live price quote, the player's own progress and history.
 */
class DetailView {
    /** One row of the scrolling body: plain text or a labelled share bar. */
    private sealed interface Line
    private data class TextLine(val text: String, val color: Int) : Line
    private data class BarLine(val label: String, val count: Int, val percent: Double, val color: Int) : Line
    private var entry: DropEntry? = null
    private var from = Rect(0, 0, 0, 0)
    private var startNanos = 0L
    private var closing = false
    private val scroll = ScrollState(step = 10)
    private var body = Rect(0, 0, 0, 0)
    private val dateFmt = DateTimeFormatter.ofPattern("MMM d yyyy, HH:mm").withZone(ZoneId.systemDefault())

    val isOpen: Boolean get() = entry != null

    fun open(e: DropEntry, fromRect: Rect) {
        entry = e
        from = fromRect
        startNanos = System.nanoTime()
        closing = false
        scroll.reset()
    }

    fun close() {
        if (entry == null || closing) return
        // Reverse from wherever the opening animation currently is.
        val p = progress()
        closing = true
        startNanos = System.nanoTime() - ((1f - p) * CLOSE_MS * 1_000_000).toLong()
    }

    private fun elapsedMs() = (System.nanoTime() - startNanos) / 1_000_000f

    /** 0 = collapsed into the card, 1 = fully open. */
    private fun progress(): Float =
        if (closing) 1f - (elapsedMs() / CLOSE_MS).coerceIn(0f, 1f) else (elapsedMs() / OPEN_MS).coerceIn(0f, 1f)

    fun scrolled(mx: Double, my: Double, amount: Double): Boolean {
        if (!isOpen) return false
        if (body.contains(mx, my)) scroll.wheel(amount)
        return true
    }

    fun render(g: GuiGraphicsExtractor, font: Font, screenW: Int, screenH: Int, mouseX: Int, mouseY: Int, hits: HitMap) {
        val e = entry ?: return
        val raw = progress()
        if (closing && raw <= 0f) {
            entry = null
            return
        }
        val t = if (closing) Draw.easeInOutCubic(raw) else Draw.easeOutCubic(raw)

        // Target: ~65% of the screen, but never cramped on small windows.
        val tw = (screenW * 0.65f).toInt().coerceAtLeast(300).coerceAtMost(screenW - 16)
        val th = (screenH * 0.65f).toInt().coerceAtLeast(220).coerceAtMost(screenH - 16)
        val target = Rect((screenW - tw) / 2, (screenH - th) / 2, tw, th)
        val r = Rect(
            lerp(from.x, target.x, t), lerp(from.y, target.y, t),
            lerp(from.w, target.w, t), lerp(from.h, target.h, t),
        )

        // Overlay + click-outside-to-close (registered first so the panel sits above it).
        g.fill(0, 0, screenW, screenH, RareTheme.withAlpha(0x05060B, (150 * t).toInt()))
        hits.add(Rect(0, 0, screenW, screenH), ripple = false) { _ -> close(); true }
        hits.add(r, ripple = false) { _ -> true }

        val rarityColor = RareTheme.rarityColor(e.safeRarity)
        Draw.shadow(g, r.x, r.y, r.w, r.h, 110)
        Draw.panel(g, r.x, r.y, r.w, r.h, RareTheme.bgPanel, Draw.lerpColor(RareTheme.border, rarityColor, t))
        Draw.vgradient(g, r.x + 1, r.y + 1, r.w - 2, (r.h / 3).coerceAtMost(60), RareTheme.withAlpha(rarityColor and 0xFFFFFF, (34 * t).toInt()), RareTheme.withAlpha(rarityColor and 0xFFFFFF, 0))

        // Icon travels from the card's icon spot to the header, growing 16 -> 48 px.
        val iconSize = lerp(16, 48, t)
        val iconX = lerp(from.centerX - 8, target.x + 16, t)
        val iconY = lerp(from.y + 10, target.y + 16, t)
        if (t > 0.6f) {
            Draw.rfill(g, target.x + 12, target.y + 12, 56, 56, RareTheme.withAlpha(0x000000, (90 * t).toInt()))
            Draw.routline(g, target.x + 12, target.y + 12, 56, 56, RareTheme.withAlpha(rarityColor and 0xFFFFFF, (160 * t).toInt()))
        }
        ItemIcons.draw(g, e.safeId, e.safeCategory, iconX, iconY, iconSize)

        if (raw < 0.98f || closing) return // content appears once the panel has settled
        renderContent(g, font, e, target, mouseX, mouseY, hits)
        // Then the content fades in over ~180 ms (the icon stays put, it has already arrived).
        val fade = ((elapsedMs() - OPEN_MS) / 180f).coerceIn(0f, 1f)
        if (fade < 1f) {
            val a = ((1f - Draw.easeOutCubic(fade)) * 255).toInt()
            val cover = RareTheme.withAlpha(RareTheme.bgPanel and 0xFFFFFF, a)
            g.fill(target.x + 74, target.y + 2, target.right - 2, target.y + 74, cover)
            g.fill(target.x + 2, target.y + 74, target.right - 2, target.bottom - 2, cover)
        }
    }

    private fun renderContent(g: GuiGraphicsExtractor, font: Font, e: DropEntry, r: Rect, mx: Int, my: Int, hits: HitMap) {
        val rarity = Rarity.parse(e.safeRarity)
        val rarityColor = RareTheme.rarityColor(e.safeRarity)
        val meta = DropCatalog.meta(e.safeId)
        val headX = r.x + 78
        val headW = r.right - headX - 30

        // Close button
        val closeBtn = Rect(r.right - 22, r.y + 8, 14, 14)
        val closeH = Motion.hover("detail:close", closeBtn.contains(mx.toDouble(), my.toDouble()))
        if (closeH > 0f) Draw.rfill(g, closeBtn.x - 1, closeBtn.y - 1, closeBtn.w + 2, closeBtn.h + 2, RareTheme.withAlpha(0xFF6B7A, (50 * closeH).toInt()))
        Draw.text(g, font, "✕", closeBtn.x + 4, closeBtn.y + 3, Draw.lerpColor(RareTheme.textMuted, RareTheme.red, closeH))
        hits.add(closeBtn) { _ -> close(); true }

        // Header
        Draw.heading(g, font, Draw.fit(font, e.safeName, headW), headX, r.y + 16, rarityColor)
        val typeLine = meta?.lore?.lastOrNull()?.let { stripCodes(it) }?.takeIf { it.isNotBlank() } ?: rarity.label.uppercase()
        Draw.textFit(g, font, typeLine, headX, r.y + 29, headW, rarityColor)
        Draw.textFit(g, font, "${DropCatalog.label(e.safeCategory)} › ${e.safeSubgroup}", headX, r.y + 41, headW, RareTheme.textMuted)
        Draw.textFit(g, font, e.safeId, headX, r.y + 53, headW, RareTheme.textDim)

        // Body: two columns when wide, one scrolling column when narrow.
        val top = r.y + 76
        val bottomBar = 28
        body = Rect(r.x + 12, top, r.w - 24, r.bottom - bottomBar - top)
        val wide = body.w >= 420
        val colGap = 14
        val leftW = if (wide) (body.w - colGap) * 5 / 11 else body.w
        val left = info(font, e, leftW)
        val rightW = if (wide) body.w - leftW - colGap - 8 else body.w - 8
        val right = acquisitions(font, e, rightW) + listOf<Line>(TextLine("", 0)) + loreLines(font, meta?.lore.orEmpty(), rightW, meta?.wiki)

        val lineH = 10
        val content = if (wide) maxOf(left.size, right.size + 1) * lineH else (left.size + right.size + 2) * lineH
        scroll.update(content, body.h)
        g.enableScissor(body.x, body.y, body.right, body.bottom)
        var y = body.y - scroll.offset
        for (line in left) {
            if (y + lineH > body.y && y < body.bottom) drawLine(g, font, line, body.x, y, leftW)
            y += lineH
        }
        val rightX: Int
        if (wide) {
            rightX = body.x + leftW + colGap
            val boxTop = body.y - scroll.offset
            Draw.rfill(g, rightX - 6, boxTop - 2, body.right - rightX + 6, right.size * lineH + 8, RareTheme.withAlpha(0x000000, 60))
            y = boxTop + 2
        } else {
            rightX = body.x + 4
            y += lineH
        }
        for (line in right) {
            if (y + lineH > body.y && y < body.bottom) drawLine(g, font, line, rightX, y, rightW)
            y += lineH
        }
        g.disableScissor()
        com.blazepack.alldrops.gui.DropGrid.scrollbar(
            com.blazepack.alldrops.gui.pages.PageContext(g, font, body, mx, my, hits), body, scroll,
        )

        // Footer: toggle obtained
        val obtained = ProgressStore.isObtained(e.safeId)
        val label = if (obtained) "Remove from collection" else "Mark as obtained"
        val btn = Rect(r.x + 12, r.bottom - 22, font.width(label) + 16, 16)
        com.blazepack.alldrops.gui.DropGrid.button(
            com.blazepack.alldrops.gui.pages.PageContext(g, font, btn, mx, my, hits), btn, label,
            if (obtained) RareTheme.orange else RareTheme.green, key = "detail:toggle",
        )
        hits.add(btn) { b -> if (b == 0) { ProgressStore.toggleManual(e.safeId); true } else false }
        Draw.textFit(g, font, "Esc or click outside to close", btn.right + 10, btn.y + 4, r.right - btn.right - 22, RareTheme.textDim)
    }

    /** Left column: progress, market, drop info, sources. */
    private fun info(font: Font, e: DropEntry, w: Int): List<Line> {
        val out = mutableListOf<Line>()
        fun section(title: String) {
            if (out.isNotEmpty()) out += TextLine("", 0)
            out += TextLine(title, RareTheme.gold)
        }
        fun row(s: String, c: Int = RareTheme.text) = Draw.wrap(font, s, w).forEach { out += TextLine(it, c) }

        section("Your collection")
        val progress = ProgressStore.get(e.safeId)
        if (progress != null) {
            row("Obtained ${progress.count}x", RareTheme.green)
            if (progress.at > 0) row("First obtained ${dateFmt.format(Instant.ofEpochMilli(progress.at))}", RareTheme.textMuted)
        } else {
            row("Not obtained yet", RareTheme.orange)
        }

        section("Market price")
        val q = PriceStore.quote(e.safeId)
        if (q == null) {
            row("No market data — not sold on the Bazaar or Auction House, or no recent sales.", RareTheme.textMuted)
        } else {
            row(PriceStore.format(q.value) + " coins", RareTheme.gold)
            row(q.source.label + " · updated " + PriceStore.ago(System.currentTimeMillis() - q.updatedAt), RareTheme.textMuted)
            when (q.source) {
                PriceSource.BAZAAR -> {
                    q.instaSell?.let { row("Insta-sell: ${PriceStore.format(it)}") }
                    q.instaBuy?.let { row("Insta-buy: ${PriceStore.format(it)}") }
                }
                PriceSource.AUCTION_SALES -> {
                    if (q.salesMin != null && q.salesMax != null) row("Recent sales: ${PriceStore.format(q.salesMin)} – ${PriceStore.format(q.salesMax)}")
                    q.salesVolume?.let { row("Sales per day: ${"%.1f".format(it)}", RareTheme.textMuted) }
                    q.lowestBin?.let { row("Lowest BIN: ${PriceStore.format(it)}") }
                }
                PriceSource.LOWEST_BIN -> row("Cheapest current listing; sales data not fetched yet.", RareTheme.textMuted)
            }
        }

        section("How to get it")
        e.safeSources.forEach { row("• $it", RareTheme.text) }
        val detect = when (e.safeDetect) {
            "magic_find" -> "Tracked automatically from RARE DROP chat messages."
            "dye_wow" -> "Tracked automatically from the WOW! dye broadcast."
            "rare_crop" -> "Tracked automatically from RARE CROP messages."
            "pet_drop" -> "Tracked automatically from PET DROP messages."
            "chest" -> "Dungeon chest loot: tracked when you claim it from a reward chest (in the dungeon or at Croesus) or when a RARE REWARD! line names it."
            else -> "Not announced in chat: mark it with the button below."
        }
        row(detect, RareTheme.textDim)
        e.notes?.takeIf { it.isNotBlank() }?.let { row(it, RareTheme.textDim) }

        dropRates(e, ::section, ::row)
        return out
    }

    /**
     * "Drop Rates & Availability": base odds from the catalog, then every modifier that applies
     * with its live status. Multiplied odds are only shown for a documented multiplier.
     */
    private fun dropRates(e: DropEntry, section: (String) -> Unit, row: (String, Int) -> Unit) {
        section("Drop Rates & Availability")
        val odds = DropOdds.get(e.safeId)
        if (odds != null) {
            val multi = if (e.safeSources.size > 1) " (best listed source)" else ""
            row("Base drop chance: ${oneIn(odds.oneIn.toDouble())} per ${odds.per}$multi", RareTheme.cyan)
        } else {
            row("Base drop chance: not published for this item.", RareTheme.textMuted)
        }
        val applied = DropRates.applied(e).sortedBy {
            when (it.status) { ModifierStatus.ACTIVE -> 0; ModifierStatus.UNKNOWN -> 1; ModifierStatus.INACTIVE -> 2; ModifierStatus.ALWAYS -> 3 }
        }
        if (applied.isEmpty()) row("No known drop-rate modifiers or event windows.", RareTheme.textMuted)
        for (m in applied) {
            val (mark, color, state) = when (m.status) {
                ModifierStatus.ACTIVE -> Triple("●", RareTheme.green, "active now")
                ModifierStatus.INACTIVE -> Triple("○", RareTheme.textMuted, "not active")
                ModifierStatus.UNKNOWN -> Triple("?", RareTheme.orange, "status unknown")
                ModifierStatus.ALWAYS -> Triple("◆", RareTheme.cyan, kindLabel(m.def.kind))
            }
            row("", 0)
            row("$mark ${m.def.title} · $state", color)
            m.def.effect?.let { row(it, RareTheme.textMuted) }
            m.multiplier?.let { mult ->
                row("Drop rate multiplier: ${trim(mult)}x", RareTheme.gold)
                if (odds != null) {
                    val word = if (m.status == ModifierStatus.ACTIVE) "Modified" else "When active"
                    row("$word drop chance: ${oneIn(DropModifiers.modifiedOneIn(odds.oneIn.toDouble(), mult))}", RareTheme.gold)
                }
            } ?: m.def.multiplierNote?.let { row("Drop rate multiplier: $it", RareTheme.gold) }
            m.def.requirement?.let { row("Requirement: $it", RareTheme.text) }
            if (m.status != ModifierStatus.ALWAYS) row(m.detail, color)
            m.partialSources?.let { row("Only these sources depend on it: ${it.joinToString(", ")}", RareTheme.textMuted) }
            row("Type: ${kindLabel(m.def.kind)}${if (m.gates) " · only obtainable while active" else ""}", RareTheme.textDim)
            val confidence = if (m.def.confidence == "confirmed") "confirmed" else "community wiki, not confirmed by Hypixel"
            val src = if (m.def.id == "vincent_rotation") DropRates.vincentSource() ?: m.def.sourceName else m.def.sourceName
            row("Source: ${src ?: "?"} ($confidence)", RareTheme.textDim)
        }
        val meters = DropRates.rngMeters(e.safeId)
        if (meters.isNotEmpty()) {
            row("", 0)
            row("RNG Meter score to guarantee it:", RareTheme.text)
            row(meters.joinToString(" · ") { "${meterLabel(it.meter)} ${"%,d".format(it.score)}" }, RareTheme.textMuted)
        }
        if (odds != null && applied.any { it.multiplier != null }) {
            row("", 0)
            row("A better chance is still a chance: even boosted, most players need many attempts.", RareTheme.textDim)
        }
    }

    /** "Acquisition History": total, share per source with bars, and the latest records. */
    private fun acquisitions(font: Font, e: DropEntry, w: Int): List<Line> {
        val out = mutableListOf<Line>()
        fun row(s: String, c: Int) = Draw.wrap(font, s, w).forEach { out += TextLine(it, c) }
        out += TextLine("Acquisition History", RareTheme.gold)
        val total = ProgressStore.get(e.safeId)?.count ?: 0
        val rows = DropHistoryStore.forItem(e.safeId)
        val tracked = rows.filter { it.sourceKey.isNotEmpty() }
        row("Total obtained: $total", if (total > 0) RareTheme.green else RareTheme.textMuted)
        val shares = AcquisitionBreakdown.of(
            tracked.map { AcquisitionRecord(it.id, it.sourceKey, it.source.substringBefore(" · "), it.at) },
            total = maxOf(total, tracked.size),
        )
        if (shares.isEmpty()) {
            row("No drops recorded yet. Sources are recorded from now on; drops from before can't be recovered, because Hypixel's API doesn't keep drop history.", RareTheme.textMuted)
            return out
        }
        out += TextLine("Source · obtained · share", RareTheme.textDim)
        val palette = listOf(RareTheme.cyan, RareTheme.purple, RareTheme.gold, RareTheme.green, RareTheme.orange, RareTheme.red)
        shares.forEachIndexed { i, sh ->
            val c = if (sh.key == AcquisitionBreakdown.UNTRACKED_KEY) RareTheme.textDim else palette[i % palette.size]
            out += BarLine(sh.label, sh.count, sh.percent, c)
        }
        if (tracked.isNotEmpty()) {
            out += TextLine("", 0)
            out += TextLine("Recent records", RareTheme.text)
            tracked.take(8).forEach { h -> row("${dateFmt.format(Instant.ofEpochMilli(h.at))} · ${h.source}", RareTheme.textMuted) }
            if (tracked.size > 8) row("…and ${tracked.size - 8} more", RareTheme.textDim)
        }
        return out
    }

    private fun drawLine(g: GuiGraphicsExtractor, font: Font, line: Line, x: Int, y: Int, w: Int) {
        when (line) {
            is TextLine -> if (line.text.isNotEmpty()) Draw.text(g, font, line.text, x, y, line.color)
            is BarLine -> {
                val right = "${line.count} · ${"%.1f".format(line.percent)}%"
                val rightW = font.width(right)
                val labelW = (w * 0.45f).toInt().coerceAtLeast(60)
                Draw.textFit(g, font, line.label, x, y, labelW - 4, RareTheme.text)
                val barX = x + labelW
                val barW = (w - labelW - rightW - 8).coerceAtLeast(10)
                Draw.bar(g, barX, y + 2, barW, 5, (line.percent / 100.0).toFloat(), line.color)
                Draw.text(g, font, right, barX + barW + 6, y, RareTheme.textMuted)
            }
        }
    }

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
        "event" -> "event-based"
        else -> "condition-dependent"
    }

    private fun meterLabel(m: String) = when {
        m.length == 2 && m[0] == 'F' -> "Floor ${m[1]}"
        m.length == 2 && m[0] == 'M' -> "Master ${m[1]}"
        else -> m
    }

    /** Right column: the in-game lore exactly as Hypixel shows it (§ codes render as colours). */
    private fun loreLines(font: Font, lore: List<String>, w: Int, wiki: String?): List<Line> {
        val out = mutableListOf<Line>()
        out += TextLine("Item description", RareTheme.gold)
        if (lore.isEmpty()) {
            out += TextLine("No item description available.", RareTheme.textMuted)
        } else {
            lore.forEach { line ->
                val clean = line.replace("{LVL}", "1")
                if (clean.isBlank()) out += TextLine("", 0) else Draw.wrap(font, clean, w).forEach { out += TextLine(it, RareTheme.textMuted) }
            }
        }
        wiki?.let {
            out += TextLine("", 0)
            out += TextLine("Wiki: ${it.substringAfter("/w/").replace('_', ' ')}", RareTheme.cyan)
        }
        return out
    }

    private fun stripCodes(s: String) = s.replace(Regex("§."), "").trim()

    private fun lerp(a: Int, b: Int, t: Float) = (a + (b - a) * t).toInt()

    companion object {
        private const val OPEN_MS = 260f
        private const val CLOSE_MS = 200f
    }
}
