package com.blazepack.alldrops.gui

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.catalog.DropEntry
import com.blazepack.alldrops.catalog.DropOdds
import com.blazepack.alldrops.core.Rarity
import com.blazepack.alldrops.gui.layout.HitMap
import com.blazepack.alldrops.gui.layout.Rect
import com.blazepack.alldrops.gui.layout.ScrollState
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.PriceSource
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore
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
        hits.add(Rect(0, 0, screenW, screenH)) { _ -> close(); true }
        hits.add(r) { _ -> true }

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
    }

    private fun renderContent(g: GuiGraphicsExtractor, font: Font, e: DropEntry, r: Rect, mx: Int, my: Int, hits: HitMap) {
        val rarity = Rarity.parse(e.safeRarity)
        val rarityColor = RareTheme.rarityColor(e.safeRarity)
        val meta = DropCatalog.meta(e.safeId)
        val headX = r.x + 78
        val headW = r.right - headX - 30

        // Close button
        val closeBtn = Rect(r.right - 22, r.y + 8, 14, 14)
        val closeHover = closeBtn.contains(mx.toDouble(), my.toDouble())
        if (closeHover) Draw.rfill(g, closeBtn.x - 1, closeBtn.y - 1, closeBtn.w + 2, closeBtn.h + 2, RareTheme.withAlpha(0xFF6B7A, 50))
        Draw.text(g, font, "✕", closeBtn.x + 4, closeBtn.y + 3, if (closeHover) RareTheme.red else RareTheme.textMuted)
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
        val right = loreLines(font, meta?.lore.orEmpty(), if (wide) body.w - leftW - colGap - 8 else body.w - 8, meta?.wiki)

        val lineH = 10
        val content = if (wide) maxOf(left.size, right.size + 1) * lineH else (left.size + right.size + 2) * lineH
        scroll.update(content, body.h)
        g.enableScissor(body.x, body.y, body.right, body.bottom)
        var y = body.y - scroll.offset
        for ((text, color) in left) {
            if (y + lineH > body.y && y < body.bottom) Draw.text(g, font, text, body.x, y, color)
            y += lineH
        }
        val loreX: Int
        if (wide) {
            loreX = body.x + leftW + colGap
            val boxTop = body.y - scroll.offset
            Draw.rfill(g, loreX - 6, boxTop - 2, body.right - loreX + 6, right.size * lineH + 8, RareTheme.withAlpha(0x000000, 60))
            y = boxTop + 2
        } else {
            loreX = body.x + 4
            y += lineH
        }
        for ((text, color) in right) {
            if (y + lineH > body.y && y < body.bottom) Draw.text(g, font, text, loreX, y, color)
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
        val hov = btn.contains(mx.toDouble(), my.toDouble())
        Draw.panel(g, btn.x, btn.y, btn.w, btn.h, if (hov) RareTheme.bgHover else RareTheme.bgRaised, if (obtained) RareTheme.orange else RareTheme.green)
        Draw.centered(g, font, label, btn.centerX, btn.y + 4, RareTheme.text)
        hits.add(btn) { b -> if (b == 0) { ProgressStore.toggleManual(e.safeId); true } else false }
        Draw.textFit(g, font, "Esc or click outside to close", btn.right + 10, btn.y + 4, r.right - btn.right - 22, RareTheme.textDim)
    }

    /** Left column: progress, market, drop info, sources. */
    private fun info(font: Font, e: DropEntry, w: Int): List<Pair<String, Int>> {
        val out = mutableListOf<Pair<String, Int>>()
        fun section(title: String) {
            if (out.isNotEmpty()) out += "" to 0
            out += title to RareTheme.gold
        }
        fun row(s: String, c: Int = RareTheme.text) = Draw.wrap(font, s, w).forEach { out += it to c }

        section("Your collection")
        val progress = ProgressStore.get(e.safeId)
        val logged = DropHistoryStore.all().filter { it.id == e.safeId }
        if (progress != null) {
            row("Obtained ${progress.count}x", RareTheme.green)
            if (progress.at > 0) row("First obtained ${dateFmt.format(Instant.ofEpochMilli(progress.at))}", RareTheme.textMuted)
        } else {
            row("Not obtained yet", RareTheme.orange)
        }
        if (logged.isNotEmpty()) {
            row("Logged drops: ${logged.size} · last ${dateFmt.format(Instant.ofEpochMilli(logged.first().at))}", RareTheme.textMuted)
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
        DropOdds.get(e.safeId)?.let { row("Base chance: ${it.label} per ${it.per}", RareTheme.cyan) }
        val detect = when (e.safeDetect) {
            "magic_find" -> "Tracked automatically from RARE DROP chat messages."
            "dye_wow" -> "Tracked automatically from the WOW! dye broadcast."
            "rare_crop" -> "Tracked automatically from RARE CROP messages."
            "pet_drop" -> "Tracked automatically from PET DROP messages."
            "chest" -> "Dungeon chest loot: not announced in chat, so mark it with the button below."
            else -> "Not announced in chat: mark it with the button below."
        }
        row(detect, RareTheme.textDim)
        e.notes?.takeIf { it.isNotBlank() }?.let { row(it, RareTheme.textDim) }
        return out
    }

    /** Right column: the in-game lore exactly as Hypixel shows it (§ codes render as colours). */
    private fun loreLines(font: Font, lore: List<String>, w: Int, wiki: String?): List<Pair<String, Int>> {
        val out = mutableListOf<Pair<String, Int>>()
        out += "Item description" to RareTheme.gold
        if (lore.isEmpty()) {
            out += "No item description available." to RareTheme.textMuted
        } else {
            lore.forEach { line ->
                val clean = line.replace("{LVL}", "1")
                if (clean.isBlank()) out += "" to 0 else Draw.wrap(font, clean, w).forEach { out += it to RareTheme.textMuted }
            }
        }
        wiki?.let {
            out += "" to 0
            out += "Wiki: ${it.substringAfter("/w/").replace('_', ' ')}" to RareTheme.cyan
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
