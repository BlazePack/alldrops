package com.blazepack.alldrops.gui

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.gui.pages.HistoryPage
import com.blazepack.alldrops.gui.pages.NavSection
import com.blazepack.alldrops.gui.pages.OverviewPage
import com.blazepack.alldrops.gui.pages.RarePage
import com.blazepack.alldrops.gui.pages.SettingsPage
import com.blazepack.alldrops.gui.pages.SlayerPage
import com.blazepack.alldrops.gui.pages.StatsPage
import com.blazepack.alldrops.gui.theme.Draw
import com.blazepack.alldrops.gui.theme.RareTheme
import com.blazepack.alldrops.progress.ProgressStore
import com.blazepack.alldrops.progress.SettingsStore
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component

/**
 * RareTrack — premium SkyBlock drop tracker shell.
 * Left sidebar nav + themed content pages.
 */
class RareTrackScreen : Screen(Component.literal("RareTrack")) {
    private var section = NavSection.OVERVIEW
    private var navScroll = 0

    private val overview = OverviewPage().also { it.bindSection(NavSection.OVERVIEW) }
    private val history = HistoryPage()
    private val slayer = SlayerPage()
    private val stats = StatsPage()
    private val settings = SettingsPage()

    private fun page(): RarePage = when (section) {
        NavSection.OVERVIEW -> overview
        NavSection.HISTORY -> history
        NavSection.SLAYERS -> slayer
        NavSection.STATS -> stats
        NavSection.SETTINGS -> settings
        // Category collection grids
        NavSection.DUNGEONS,
        NavSection.DYES,
        NavSection.FARMING,
        NavSection.FISHING,
        NavSection.MINING,
        NavSection.DIANA,
        -> overview
    }

    private fun select(nav: NavSection) {
        section = nav
        when (nav) {
            NavSection.OVERVIEW -> overview.bindSection(NavSection.OVERVIEW)
            NavSection.DUNGEONS,
            NavSection.DYES,
            NavSection.FARMING,
            NavSection.FISHING,
            NavSection.MINING,
            NavSection.DIANA,
            -> overview.bindSection(nav)
            // Slayers keeps the dedicated boss tracker; category items still via Overview chips
            else -> Unit
        }
    }

    /** Layout metrics shared by render + click. */
    private data class NavLayout(
        val sideX: Int,
        val sideY: Int,
        val sideH: Int,
        val listTop: Int,
        val listH: Int,
        val navH: Int,
        val step: Int,
        val maxScroll: Int,
    )

    private fun navLayout(winX: Int, winY: Int, winW: Int, winH: Int): NavLayout {
        val sideX = winX + 2
        val sideY = winY + RareTheme.headerH + 2
        val sideH = winH - RareTheme.headerH - 4
        val footerReserve = 64
        val listTop = sideY + 16
        val listH = sideH - footerReserve - 16
        val navH = RareTheme.navItemH
        val step = navH + 2
        val contentH = NavSection.entries.size * step
        val maxScroll = (contentH - listH).coerceAtLeast(0)
        return NavLayout(sideX, sideY, sideH, listTop, listH, navH, step, maxScroll)
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        extractBackground(graphics, mouseX, mouseY, delta)
        graphics.nextStratum()

        val winX = 16
        val winY = 12
        val winW = width - 32
        val winH = height - 24

        Draw.glowPanel(graphics, winX, winY, winW, winH, RareTheme.bg, RareTheme.purple)

        Draw.panel(graphics, winX + 1, winY + 1, winW - 2, RareTheme.headerH, RareTheme.bgRaised, RareTheme.border)
        Draw.centered(graphics, font, "RareTrack", winX + winW / 2, winY + 10, RareTheme.gold)
        val status = if (SettingsStore.settings.trackingEnabled) "Tracking ON" else "Tracking OFF"
        Draw.text(
            graphics,
            font,
            status,
            winX + winW - font.width(status) - 28,
            winY + 10,
            if (SettingsStore.settings.trackingEnabled) RareTheme.green else RareTheme.red,
        )
        Draw.text(graphics, font, "✕", winX + winW - 14, winY + 10, RareTheme.textMuted)

        val layout = navLayout(winX, winY, winW, winH)
        navScroll = navScroll.coerceIn(0, layout.maxScroll)

        Draw.panel(graphics, layout.sideX, layout.sideY, RareTheme.sidebarW, layout.sideH, RareTheme.bgPanel, RareTheme.border)
        Draw.text(graphics, font, "NAV", layout.sideX + 10, layout.sideY + 4, RareTheme.textDim)

        graphics.enableScissor(
            layout.sideX + 2,
            layout.listTop,
            layout.sideX + RareTheme.sidebarW - 2,
            layout.listTop + layout.listH,
        )
        var navY = layout.listTop - navScroll
        for (nav in NavSection.entries) {
            val active = section == nav
            val hovered = Draw.hit(
                mouseX.toDouble(),
                mouseY.toDouble(),
                layout.sideX + 6,
                navY,
                RareTheme.sidebarW - 12,
                layout.navH,
            )
            val fill = when {
                active -> RareTheme.withAlpha(0xA875FF, 70)
                hovered -> RareTheme.bgHover
                else -> RareTheme.bgRaised
            }
            Draw.panel(
                graphics,
                layout.sideX + 6,
                navY,
                RareTheme.sidebarW - 12,
                layout.navH,
                fill,
                if (active) RareTheme.purple else RareTheme.border,
            )
            Draw.text(
                graphics,
                font,
                nav.label,
                layout.sideX + 12,
                navY + 4,
                if (active) RareTheme.text else RareTheme.textMuted,
            )
            navY += layout.step
        }
        graphics.disableScissor()

        val got = ProgressStore.obtainedCount()
        val total = DropCatalog.entryCount().coerceAtLeast(1)
        val pct = got.toFloat() / total
        val footY = layout.sideY + layout.sideH - 58
        Draw.progressRing(
            graphics,
            layout.sideX + RareTheme.sidebarW / 2,
            footY + 18,
            16,
            pct,
            RareTheme.border,
            RareTheme.cyan,
            3,
        )
        Draw.centered(graphics, font, "${(pct * 100).toInt()}%", layout.sideX + RareTheme.sidebarW / 2, footY + 14, RareTheme.text)
        Draw.centered(graphics, font, "$got/$total", layout.sideX + RareTheme.sidebarW / 2, footY + 40, RareTheme.textMuted)

        graphics.nextStratum()
        val contentX = layout.sideX + RareTheme.sidebarW + 8
        val contentY = layout.sideY + 6
        val contentW = winX + winW - contentX - 8
        val contentH = layout.sideH - 12
        Draw.panel(graphics, contentX - 4, contentY - 4, contentW + 8, contentH + 8, RareTheme.bgRaised, RareTheme.border)
        page().render(graphics, font, contentX, contentY, contentW, contentH, mouseX, mouseY)
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        val winX = 16
        val winY = 12
        val winW = width - 32
        val winH = height - 24

        if (event.button() == 0 && Draw.hit(event.x(), event.y(), winX + winW - 18, winY + 6, 14, 14)) {
            onClose()
            return true
        }

        val layout = navLayout(winX, winY, winW, winH)
        if (event.button() == 0) {
            var navY = layout.listTop - navScroll
            for (nav in NavSection.entries) {
                if (Draw.hit(event.x(), event.y(), layout.sideX + 6, navY, RareTheme.sidebarW - 12, layout.navH) &&
                    event.y() >= layout.listTop &&
                    event.y() < layout.listTop + layout.listH
                ) {
                    select(nav)
                    return true
                }
                navY += layout.step
            }
        }

        val contentX = layout.sideX + RareTheme.sidebarW + 8
        val contentY = layout.sideY + 6
        val contentW = winX + winW - contentX - 8
        val contentH = winH - RareTheme.headerH - 16

        when (val p = page()) {
            is OverviewPage -> if (p.onChipClick(font, contentX, contentY, event.x(), event.y())) return true
            is HistoryPage -> if (p.onFilterClick(font, contentX, contentY, event.x(), event.y())) return true
            is SettingsPage -> if (p.onClick(font, contentX, contentY, contentW, event)) return true
            else -> Unit
        }
        if (page().mouseClicked(event, contentX, contentY, contentW, contentH)) return true
        return super.mouseClicked(event, doubleClick)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        val winX = 16
        val winY = 12
        val winW = width - 32
        val winH = height - 24
        val layout = navLayout(winX, winY, winW, winH)

        // Scroll NAV when hovering sidebar list
        if (Draw.hit(mouseX, mouseY, layout.sideX, layout.listTop, RareTheme.sidebarW, layout.listH)) {
            navScroll = (navScroll - (scrollY * 14).toInt()).coerceIn(0, layout.maxScroll)
            return true
        }

        val contentX = layout.sideX + RareTheme.sidebarW + 8
        val contentY = layout.sideY + 6
        val contentW = winX + winW - contentX - 8
        val contentH = winH - RareTheme.headerH - 16
        if (page().mouseScrolled(mouseX, mouseY, scrollX, scrollY, contentX, contentY, contentW, contentH)) {
            return true
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
    }
}
