package com.blazepack.alldrops.gui

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.gui.layout.HitMap
import com.blazepack.alldrops.gui.layout.Rect
import com.blazepack.alldrops.gui.layout.ScrollState
import com.blazepack.alldrops.gui.pages.CategoryBrowsePage
import com.blazepack.alldrops.gui.pages.HistoryPage
import com.blazepack.alldrops.gui.pages.NavSection
import com.blazepack.alldrops.gui.pages.OverviewPage
import com.blazepack.alldrops.gui.pages.PageContext
import com.blazepack.alldrops.gui.pages.PageKey
import com.blazepack.alldrops.gui.pages.RarePage
import com.blazepack.alldrops.gui.pages.SettingsPage
import com.blazepack.alldrops.gui.pages.StatsPage
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore
import com.blazepack.alldrops.progress.SettingsStore
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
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
    private var section = NavSection.OVERVIEW
    private val navScroll = ScrollState(step = 14)
    private val hits = HitMap()

    private val overview = OverviewPage()
    private val history = HistoryPage()
    private val browse = CategoryBrowsePage()
    private val stats = StatsPage()
    private val settings = SettingsPage()

    private fun page(): RarePage = when (section) {
        NavSection.OVERVIEW -> overview
        NavSection.HISTORY -> history
        NavSection.STATS -> stats
        NavSection.SETTINGS -> settings
        else -> browse
    }

    private fun select(nav: NavSection) {
        section = nav
        if (nav.kind == NavSection.Kind.CATEGORY && nav.categoryFilter != null) {
            browse.bind(nav.categoryFilter, DropCatalog.label(nav.categoryFilter))
        }
        if (nav == NavSection.OVERVIEW) overview.bindSection(NavSection.OVERVIEW)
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
    private fun layout(): ScreenLayout {
        val margin = if (width < 420) 4 else if (width < 640) 10 else 16
        val marginY = if (height < 260) 4 else 12
        val window = Rect(margin, marginY, width - margin * 2, height - marginY * 2)
        val header = Rect(window.x + 1, window.y + 1, window.w - 2, RareTheme.headerH)
        val close = Rect(window.right - 20, window.y + 6, 16, 16)
        val sideW = if (window.w < 380) 84 else RareTheme.sidebarW
        val sidebar = Rect(window.x + 2, header.bottom + 2, sideW, window.bottom - header.bottom - 4)
        val showFooter = sidebar.h >= 12 * (RareTheme.navItemH + 2) + 16 + 64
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

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        extractBackground(graphics, mouseX, mouseY, delta)
        graphics.nextStratum()
        hits.clear()

        val l = layout()
        if (l.content.w < 160 || l.content.h < 120) {
            Draw.centered(graphics, font, "RareTrack needs a bigger window", width / 2, height / 2 - 10, RareTheme.gold)
            Draw.centered(graphics, font, "Lower your GUI scale or enlarge the game", width / 2, height / 2 + 4, RareTheme.textMuted)
            return
        }
        val w = l.window

        Draw.glowPanel(graphics, w.x, w.y, w.w, w.h, RareTheme.bg, RareTheme.purple)
        Draw.panel(graphics, l.header.x, l.header.y, l.header.w, l.header.h, RareTheme.bgRaised, RareTheme.border)
        Draw.centered(graphics, font, "RareTrack", w.centerX, w.y + 10, RareTheme.gold)
        val tracking = SettingsStore.settings.trackingEnabled
        val status = if (tracking) "Tracking ON" else "Tracking OFF"
        val statusX = l.close.x - font.width(status) - 8
        if (statusX > w.centerX + font.width("RareTrack") / 2 + 8) {
            Draw.text(graphics, font, status, statusX, w.y + 10, if (tracking) RareTheme.green else RareTheme.red)
        }
        val closeHover = l.close.contains(mouseX.toDouble(), mouseY.toDouble())
        Draw.text(graphics, font, "✕", l.close.x + 4, l.close.y + 4, if (closeHover) RareTheme.red else RareTheme.textMuted)
        hits.add(l.close) { b -> if (b == 0) { onClose(); true } else false }

        renderSidebar(graphics, l, mouseX, mouseY)

        graphics.nextStratum()
        val f = l.contentFrame
        Draw.panel(graphics, f.x, f.y, f.w, f.h, RareTheme.bgRaised, RareTheme.border)
        val ctx = PageContext(graphics, font, l.content, mouseX, mouseY, hits)
        page().render(ctx)

        ctx.tooltip?.let {
            graphics.nextStratum()
            Draw.tooltip(graphics, font, it, mouseX, mouseY, width, height)
        }
    }

    private fun renderSidebar(graphics: GuiGraphicsExtractor, l: ScreenLayout, mouseX: Int, mouseY: Int) {
        val s = l.sidebar
        Draw.panel(graphics, s.x, s.y, s.w, s.h, RareTheme.bgPanel, RareTheme.border)
        Draw.text(graphics, font, "NAV", s.x + 10, s.y + 4, RareTheme.textDim)

        val navH = RareTheme.navItemH
        val step = navH + 2
        navScroll.update(NavSection.entries.size * step, l.navList.h)
        graphics.enableScissor(l.navList.x, l.navList.y, l.navList.right, l.navList.bottom)
        NavSection.entries.forEachIndexed { i, nav ->
            val r = Rect(s.x + 6, l.navList.y + i * step - navScroll.offset, s.w - 12, navH)
            val active = section == nav
            val hovered = r.contains(mouseX.toDouble(), mouseY.toDouble()) && l.navList.contains(mouseX.toDouble(), mouseY.toDouble())
            val fill = when {
                active -> RareTheme.withAlpha(0xA875FF, 70)
                hovered -> RareTheme.bgHover
                else -> RareTheme.bgRaised
            }
            Draw.panel(graphics, r.x, r.y, r.w, r.h, fill, if (active) RareTheme.purple else RareTheme.border)
            Draw.textFit(graphics, font, nav.label, r.x + 6, r.y + 4, r.w - 8, if (active) RareTheme.text else RareTheme.textMuted)
            hits.add(r, l.navList) { b -> if (b == 0) { select(nav); true } else false }
        }
        graphics.disableScissor()

        val footer = l.footer ?: return
        val got = ProgressStore.obtainedCount()
        val total = DropCatalog.entryCount()
        val pct = if (total == 0) 0f else got.toFloat() / total
        val cx = footer.centerX
        Draw.progressRing(graphics, cx, footer.y + 24, 16, pct, RareTheme.border, RareTheme.cyan, 3)
        Draw.centered(graphics, font, "${(pct * 100).toInt()}%", cx, footer.y + 20, RareTheme.text)
        Draw.centered(graphics, font, "$got/$total", cx, footer.y + 46, RareTheme.textMuted)
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        if (hits.click(event.x(), event.y(), event.button())) return true
        return super.mouseClicked(event, doubleClick)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        val l = layout()
        if (l.navList.contains(mouseX, mouseY)) {
            navScroll.wheel(scrollY)
            return true
        }
        if (l.content.contains(mouseX, mouseY) && page().mouseScrolled(mouseX, mouseY, scrollY, l.content)) return true
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
    }

    /**
     * Keyboard navigation: Tab / Shift+Tab switch sections, arrows + PgUp/PgDn/Home/End scroll,
     * S / Shift+S cycle sort, R reverses, M toggles missing-only, Esc leaves a subgroup first.
     */
    override fun keyPressed(event: KeyEvent): Boolean {
        val shift = (event.modifiers() and GLFW.GLFW_MOD_SHIFT) != 0
        when (event.key()) {
            GLFW.GLFW_KEY_ESCAPE -> if (page().back()) return true
            GLFW.GLFW_KEY_TAB -> {
                val all = NavSection.entries
                val next = (section.ordinal + if (shift) all.size - 1 else 1) % all.size
                select(all[next])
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
