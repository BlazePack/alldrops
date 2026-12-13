package com.blazepack.alldrops.gui

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.gui.layout.HitMap
import com.blazepack.alldrops.gui.layout.Rect
import com.blazepack.alldrops.gui.layout.ScrollState
import com.blazepack.alldrops.gui.pages.CategoryBrowsePage
import com.blazepack.alldrops.gui.pages.HistoryPage
import com.blazepack.alldrops.gui.pages.NavItem
import com.blazepack.alldrops.gui.pages.OverviewPage
import com.blazepack.alldrops.gui.pages.PageContext
import com.blazepack.alldrops.gui.pages.PageKey
import com.blazepack.alldrops.gui.pages.RarePage
import com.blazepack.alldrops.gui.pages.SettingsPage
import com.blazepack.alldrops.gui.pages.StatsPage
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.Motion
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.ElectionStore
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore
import com.blazepack.alldrops.progress.SettingsStore
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.CharacterEvent
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import org.lwjgl.glfw.GLFW

/**
 * RareTrack — premium SkyBlock drop tracker shell.
 * Left sidebar nav + themed content pages.
 *
 * Layout is computed once per frame by [layout] from the scaled window size; drawing and
 * input both use that one result (plus the [HitMap] filled while drawing), so hit boxes
 * always match what is on screen at every GUI scale.
 */
class RareTrackScreen : Screen(Component.literal("RareTrack")) {
    private val navItems: List<NavItem> = buildList {
        add(NavItem("Overview", NavItem.Kind.OVERVIEW))
        add(NavItem("History", NavItem.Kind.HISTORY))
        DropCatalog.categoryInfos().forEach { add(NavItem(it.label, NavItem.Kind.CATEGORY, it.id)) }
        add(NavItem("Stats", NavItem.Kind.STATS))
        add(NavItem("Settings", NavItem.Kind.SETTINGS))
    }
    private var section = navItems.first()
    private val navScroll = ScrollState(step = 14)
    private val hits = HitMap()
    private val detail = DetailView()
    private val search = SearchBox { e, r -> detail.open(e, r) }
    private var switchedAt = 0L
    /** +1 when the new section is below the old one in the sidebar (content slides up), -1 above. */
    private var switchDir = 1
    /** Opening the book: the window rises and fades in. */
    private val openedAt = System.nanoTime()
    private var navSnapped = false
    private var prevAccent = RareTheme.purple

    private fun accentOf(nav: NavItem) = nav.categoryId?.let(RareTheme::categoryAccent) ?: RareTheme.purple

    private val overview = OverviewPage()
    private val history = HistoryPage()
    private val browse = CategoryBrowsePage()
    private val stats = StatsPage()
    private val settings = SettingsPage()

    private fun page(): RarePage = when (section.kind) {
        NavItem.Kind.OVERVIEW -> overview
        NavItem.Kind.HISTORY -> history
        NavItem.Kind.STATS -> stats
        NavItem.Kind.SETTINGS -> settings
        NavItem.Kind.CATEGORY -> browse
    }

    private fun select(nav: NavItem) {
        if (nav == section) {
            // Clicking the active section again returns to its start (e.g. category hub).
            page().back()
            return
        }
        switchDir = if (navItems.indexOf(nav) >= navItems.indexOf(section)) 1 else -1
        prevAccent = accentOf(section)
        section = nav
        switchedAt = System.nanoTime()
        if (nav.kind == NavItem.Kind.CATEGORY && nav.categoryId != null) browse.bind(nav.categoryId, nav.label)
        if (nav.kind == NavItem.Kind.OVERVIEW) overview.reset()
    }

    private data class ScreenLayout(
        val window: Rect,
        val header: Rect,
        val close: Rect,
        val sidebar: Rect,
        val navList: Rect,
        val footer: Rect?,
        val contentFrame: Rect,
        val content: Rect,
    )

    /** Margins and sidebar width shrink on small windows (high GUI scale) instead of overflowing. */
    private fun layout(rise: Int = 0): ScreenLayout {
        val margin = if (width < 420) 4 else if (width < 640) 10 else 16
        val marginY = if (height < 260) 4 else 12
        val window = Rect(margin, marginY + rise, width - margin * 2, height - marginY * 2)
        val header = Rect(window.x + 1, window.y + 1, window.w - 2, RareTheme.headerH)
        val close = Rect(window.right - 20, window.y + 6, 16, 16)
        val sideW = if (window.w < 380) 84 else RareTheme.sidebarW
        val sidebar = Rect(window.x + 2, header.bottom + 2, sideW, window.bottom - header.bottom - 4)
        val showFooter = sidebar.h >= 8 * (RareTheme.navItemH + 2) + 16 + 64
        val footerH = if (showFooter) 64 else 0
        val navList = Rect(sidebar.x + 2, sidebar.y + 16, sideW - 4, (sidebar.h - 16 - footerH).coerceAtLeast(0))
        val footer = if (showFooter) Rect(sidebar.x, sidebar.bottom - footerH, sideW, footerH) else null
        val contentX = sidebar.right + 8
        val content = Rect(contentX, sidebar.y + 6, window.right - contentX - 8, sidebar.h - 12)
        val frame = Rect(content.x - 4, content.y - 4, content.w + 8, content.h + 8)
        return ScreenLayout(window, header, close, sidebar, navList, footer, frame, content)
    }

    override fun init() {
        super.init()
        // Opening the book is a natural moment to refresh stale prices (no-op if fresh).
        PriceStore.refreshAsync()
    }

    /**
     * A bug in the book must never crash the game (say, mid-dungeon): the first error is logged,
     * the book closes, and a chat line points to the log.
     */
    private var failed = false

    private fun <T> guard(what: String, fallback: T, block: () -> T): T {
        if (failed) return fallback
        return try {
            block()
        } catch (e: Exception) {
            failed = true
            AllDropsClient.LOGGER.error("AllDrops book failed while {}; closing it", what, e)
            val mc = net.minecraft.client.Minecraft.getInstance()
            mc.execute {
                if (mc.screen === this) mc.setScreen(null)
                mc.player?.sendSystemMessage(Component.literal("§c[AllDrops] The book hit an error and closed. Details are in the game log."))
            }
            fallback
        }
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        guard("drawing", Unit) { extractFrame(graphics, mouseX, mouseY, delta) }
    }

    private fun extractFrame(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        extractBackground(graphics, mouseX, mouseY, delta)
        graphics.nextStratum()
        hits.clear()
        Motion.frame()
        PriceStore.refreshAsync() // cheap no-op unless a price source has gone stale
        ElectionStore.refreshAsync() // mayor perks for drop-rate modifiers, same idea

        val openT = Draw.easeOutCubic(((System.nanoTime() - openedAt) / 1_000_000f) / 260f)
        val l = layout(((1f - openT) * 14).toInt())
        if (l.content.w < 160 || l.content.h < 120) {
            Draw.centered(graphics, font, "RareTrack needs a bigger window", width / 2, height / 2 - 10, RareTheme.gold)
            Draw.centered(graphics, font, "Lower your GUI scale or enlarge the game", width / 2, height / 2 + 4, RareTheme.textMuted)
            return
        }
        // While the details view is open (or the mouse is over search results) the page gets no hover.
        val blocked = detail.isOpen || search.overDropdown(mouseX, mouseY)
        val mx = if (blocked) -1000 else mouseX
        val my = if (blocked) -1000 else mouseY
        val w = l.window

        Draw.shadow(graphics, w.x, w.y, w.w, w.h, 120)
        Draw.glowPanel(graphics, w.x, w.y, w.w, w.h, RareTheme.bg, RareTheme.purpleDim)
        Draw.vgradient(graphics, w.x + 1, w.y + 1, w.w - 2, w.h - 2, RareTheme.withAlpha(0x1A1C2C, 255), RareTheme.withAlpha(0x0E0F17, 255))
        Draw.vgradient(graphics, l.header.x + 1, l.header.y + 1, l.header.w - 2, l.header.h - 1, RareTheme.withAlpha(0x262942, 255), RareTheme.withAlpha(0x1A1C2C, 255))
        graphics.fill(l.header.x + 1, l.header.bottom, l.header.right - 1, l.header.bottom + 1, RareTheme.withAlpha(0xA875FF, 70))
        Draw.heading(graphics, font, "RareTrack", w.x + 12, w.y + 10, RareTheme.gold)
        val tracking = SettingsStore.settings.trackingEnabled
        val status = if (tracking) "● Tracking" else "○ Paused"
        val statusX = l.close.x - font.width(status) - 10
        val titleRight = w.x + 12 + font.width("RareTrack") + 14
        val showStatus = statusX > titleRight + 120
        if (showStatus) Draw.text(graphics, font, status, statusX, w.y + 10, if (tracking) RareTheme.green else RareTheme.red)
        // Global search, centred in the header between the title and the status.
        val searchRight = (if (showStatus) statusX else l.close.x) - 12
        val searchW = (searchRight - titleRight).coerceAtMost(240)
        if (searchW >= 90) {
            val sx = maxOf(titleRight, w.centerX - searchW / 2).coerceAtMost(searchRight - searchW)
            search.renderBox(graphics, font, Rect(sx, w.y + 6, searchW, 16), mx, my, hits)
        }
        val closeH = Motion.hover("close", l.close.contains(mx.toDouble(), my.toDouble()))
        if (closeH > 0f) {
            Draw.rfill(graphics, l.close.x - 1, l.close.y - 1, l.close.w + 2, l.close.h + 2, RareTheme.withAlpha(0xFF6B7A, (24 * closeH).toInt()))
            Draw.rfill(graphics, l.close.x, l.close.y, l.close.w, l.close.h, RareTheme.withAlpha(0xFF6B7A, (50 * closeH).toInt()))
        }
        Draw.text(graphics, font, "✕", l.close.x + 5, l.close.y + 4, Draw.lerpColor(RareTheme.textMuted, RareTheme.red, closeH))
        hits.add(l.close) { b -> if (b == 0) { onClose(); true } else false }

        renderSidebar(graphics, l, mx, my)

        graphics.nextStratum()
        val f = l.contentFrame
        Draw.panel(graphics, f.x, f.y, f.w, f.h, RareTheme.withAlpha(0x151622, 255), RareTheme.border)

        // Page switch: content slides in from the direction of the new section and fades from the panel colour.
        val t = Draw.easeOutCubic(((System.nanoTime() - switchedAt) / 1_000_000f) / 220f)
        val shift = ((1f - t) * 16).toInt() * switchDir
        val bounds = Rect(l.content.x, l.content.y + shift, l.content.w, l.content.h)
        val ctx = PageContext(graphics, font, bounds, mx, my, hits) { e, r -> detail.open(e, r) }
        graphics.enableScissor(f.x + 1, f.y + 1, f.right - 1, f.bottom - 1)
        page().render(ctx)
        graphics.disableScissor()
        if (t < 1f) graphics.fill(f.x + 1, f.y + 1, f.right - 1, f.bottom - 1, RareTheme.withAlpha(0x151622, ((1f - t) * 255).toInt()))
        Motion.drawPresses(graphics, 0)
        if (openT < 1f) graphics.fill(w.x, w.y, w.right, w.bottom, RareTheme.withAlpha(0x0E0F17, ((1f - openT) * 255).toInt()))

        if (!detail.isOpen && search.dropdownOpen) {
            graphics.nextStratum()
            search.renderDropdown(graphics, font, width, height, mouseX, mouseY, hits)
        }
        if (detail.isOpen) {
            graphics.nextStratum()
            detail.render(graphics, font, width, height, mouseX, mouseY, hits)
            Motion.drawPresses(graphics, 1)
        } else if (!search.overDropdown(mouseX, mouseY)) {
            ctx.tooltip?.let {
                graphics.nextStratum()
                Draw.tooltip(graphics, font, it, mouseX, mouseY, width, height)
            }
        }
    }

    private fun renderSidebar(graphics: GuiGraphicsExtractor, l: ScreenLayout, mouseX: Int, mouseY: Int) {
        val s = l.sidebar
        Draw.panel(graphics, s.x, s.y, s.w, s.h, RareTheme.withAlpha(0x151622, 255), RareTheme.border)
        Draw.text(graphics, font, "BROWSE", s.x + 10, s.y + 5, RareTheme.textDim)

        val navH = RareTheme.navItemH
        val step = navH + 2
        navScroll.update(navItems.size * step, l.navList.h)
        graphics.enableScissor(l.navList.x, l.navList.y, l.navList.right, l.navList.bottom)
        // The active highlight glides between entries instead of jumping.
        val activeIndex = navItems.indexOf(section).coerceAtLeast(0)
        val targetY = (l.navList.y + activeIndex * step - navScroll.offset).toFloat()
        if (!navSnapped) {
            Motion.snap("nav:indicator", targetY)
            navSnapped = true
        }
        val indicatorY = Motion.smooth("nav:indicator", targetY, 45f).toInt()
        val switchT = Draw.easeOutCubic(((System.nanoTime() - switchedAt) / 1_000_000f) / 220f)
        val shownAccent = Draw.lerpColor(prevAccent, accentOf(section), switchT)
        Draw.rfill(graphics, s.x + 5, indicatorY, s.w - 10, navH, RareTheme.withAlpha(shownAccent and 0xFFFFFF, 55))
        Draw.rfill(graphics, s.x + 5, indicatorY + 3, 2, navH - 6, shownAccent)
        navItems.forEachIndexed { i, nav ->
            val r = Rect(s.x + 5, l.navList.y + i * step - navScroll.offset, s.w - 10, navH)
            val active = section == nav
            val hovered = r.contains(mouseX.toDouble(), mouseY.toDouble()) && l.navList.contains(mouseX.toDouble(), mouseY.toDouble())
            val h = Motion.hover("nav:${nav.label}", hovered && !active)
            val a = Motion.hover("nav-active:${nav.label}", active, 180f)
            val press = Motion.pressAmount(r.intersect(l.navList) ?: r)
            if (h > 0f) Draw.rfill(graphics, r.x, r.y, r.w, r.h, RareTheme.withAlpha(RareTheme.bgHover and 0xFFFFFF, (255 * h).toInt()))
            // Labels slide right as they become hovered or active.
            val dx = Math.round(maxOf(h * 2f, a * 3f)) + Math.round(press)
            val color = Draw.lerpColor(RareTheme.textMuted, RareTheme.text, maxOf(h, a))
            Draw.textFit(graphics, font, nav.label, r.x + 8 + dx, r.y + 4, r.w - 10 - dx, color)
            hits.add(r, l.navList) { b -> if (b == 0) { select(nav); true } else false }
        }
        graphics.disableScissor()

        val footer = l.footer ?: return
        val got = ProgressStore.obtainedCount()
        val total = DropCatalog.entryCount()
        val pct = if (total == 0) 0f else got.toFloat() / total
        val cx = footer.centerX
        Draw.progressRing(graphics, cx, footer.y + 24, 17, pct, RareTheme.withAlpha(0x2E3148, 255), RareTheme.cyan, 3)
        Draw.centered(graphics, font, "${(pct * 100).toInt()}%", cx, footer.y + 20, RareTheme.text)
        Draw.centered(graphics, font, "$got/$total", cx, footer.y + 47, RareTheme.textMuted)
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean =
        guard("handling a click", true) { onMouseClicked(event, doubleClick) }

    private fun onMouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        Motion.pressLayer = if (detail.isOpen) 1 else 0
        // Clicking anywhere outside the search bar / results leaves the search box.
        if (search.focused && !detail.isOpen && !search.contains(event.x(), event.y())) search.blur()
        if (hits.click(event.x(), event.y(), event.button())) return true
        return super.mouseClicked(event, doubleClick)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        if (detail.scrolled(mouseX, mouseY, scrollY)) return true
        if (search.overDropdown(mouseX.toInt(), mouseY.toInt())) return true
        val l = layout()
        if (l.navList.contains(mouseX, mouseY)) {
            navScroll.wheel(scrollY)
            return true
        }
        if (l.content.contains(mouseX, mouseY) && page().mouseScrolled(mouseX, mouseY, scrollY, l.content)) return true
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
    }

    /** Typed characters go to the search box while it is focused; "/" focuses it. */
    override fun charTyped(event: CharacterEvent): Boolean {
        if (detail.isOpen) return true
        if (!search.focused) {
            if (event.codepointAsString() == "/") {
                search.focus()
                return true
            }
            return super.charTyped(event)
        }
        if (event.isAllowedChatCharacter()) search.charTyped(event.codepointAsString())
        return true
    }

    /**
     * Keyboard navigation: Tab / Shift+Tab switch sections, arrows + PgUp/PgDn/Home/End scroll,
     * S / Shift+S cycle sort, R reverses, M toggles missing-only, Esc leaves a subgroup first.
     */
    override fun keyPressed(event: KeyEvent): Boolean =
        guard("handling a key", true) { onKeyPressed(event) }

    private fun onKeyPressed(event: KeyEvent): Boolean {
        val shift = (event.modifiers() and GLFW.GLFW_MOD_SHIFT) != 0
        val ctrl = (event.modifiers() and (GLFW.GLFW_MOD_CONTROL or GLFW.GLFW_MOD_SUPER)) != 0
        if (detail.isOpen) {
            if (event.key() == GLFW.GLFW_KEY_ESCAPE) detail.close()
            return true
        }
        if (search.keyPressed(event.key(), ctrl)) return true
        if ((ctrl && event.key() == GLFW.GLFW_KEY_F)) {
            search.focus()
            return true
        }
        when (event.key()) {
            GLFW.GLFW_KEY_ESCAPE -> if (page().back()) return true
            GLFW.GLFW_KEY_TAB -> {
                val i = navItems.indexOf(section)
                select(navItems[(i + if (shift) navItems.size - 1 else 1) % navItems.size])
                return true
            }
            else -> {
                val key = when (event.key()) {
                    GLFW.GLFW_KEY_UP -> PageKey.UP
                    GLFW.GLFW_KEY_DOWN -> PageKey.DOWN
                    GLFW.GLFW_KEY_PAGE_UP -> PageKey.PAGE_UP
                    GLFW.GLFW_KEY_PAGE_DOWN -> PageKey.PAGE_DOWN
                    GLFW.GLFW_KEY_HOME -> PageKey.HOME
                    GLFW.GLFW_KEY_END -> PageKey.END
                    GLFW.GLFW_KEY_S -> if (shift) PageKey.SORT_PREVIOUS else PageKey.SORT_NEXT
                    GLFW.GLFW_KEY_R -> PageKey.SORT_REVERSE
                    GLFW.GLFW_KEY_M -> PageKey.TOGGLE_MISSING
                    else -> null
                }
                if (key != null && page().keyPressed(key)) return true
            }
        }
        return super.keyPressed(event)
    }
}
