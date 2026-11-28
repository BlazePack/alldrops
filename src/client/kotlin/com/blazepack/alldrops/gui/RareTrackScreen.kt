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

    private val overview = OverviewPage()
    private val history = HistoryPage()
    private val slayer = SlayerPage()
    private val stats = StatsPage()
    private val settings = SettingsPage()

    private fun page(): RarePage = when (section) {
        NavSection.OVERVIEW -> overview
        NavSection.HISTORY -> history
        NavSection.SLAYER -> slayer
        NavSection.STATS -> stats
        NavSection.SETTINGS -> settings
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        extractBackground(graphics, mouseX, mouseY, delta)
        graphics.nextStratum()

        val winX = 16
        val winY = 12
        val winW = width - 32
        val winH = height - 24

        // Outer window
        Draw.glowPanel(graphics, winX, winY, winW, winH, RareTheme.bg, RareTheme.purple)

        // Header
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

        // Sidebar
        val sideX = winX + 2
        val sideY = winY + RareTheme.headerH + 2
        val sideH = winH - RareTheme.headerH - 4
        Draw.panel(graphics, sideX, sideY, RareTheme.sidebarW, sideH, RareTheme.bgPanel, RareTheme.border)

        Draw.text(graphics, font, "NAV", sideX + 10, sideY + 8, RareTheme.textDim)
        var navY = sideY + 22
        for (nav in NavSection.entries) {
            val active = section == nav
            val hovered = Draw.hit(mouseX.toDouble(), mouseY.toDouble(), sideX + 6, navY, RareTheme.sidebarW - 12, 18)
            val fill = when {
                active -> RareTheme.withAlpha(0xA875FF, 70)
                hovered -> RareTheme.bgHover
                else -> RareTheme.bgRaised
            }
            Draw.panel(
                graphics,
                sideX + 6,
                navY,
                RareTheme.sidebarW - 12,
                18,
                fill,
                if (active) RareTheme.purple else RareTheme.border,
            )
            Draw.text(
                graphics,
                font,
                nav.label,
                sideX + 14,
                navY + 5,
                if (active) RareTheme.text else RareTheme.textMuted,
            )
            navY += 22
        }

        // Sidebar footer progress
        val got = ProgressStore.obtainedCount()
        val total = DropCatalog.entryCount().coerceAtLeast(1)
        val pct = got.toFloat() / total
        val footY = sideY + sideH - 70
        Draw.progressRing(graphics, sideX + RareTheme.sidebarW / 2, footY + 22, 18, pct, RareTheme.border, RareTheme.cyan, 3)
        Draw.centered(graphics, font, "${(pct * 100).toInt()}%", sideX + RareTheme.sidebarW / 2, footY + 18, RareTheme.text)
        Draw.centered(graphics, font, "$got/$total", sideX + RareTheme.sidebarW / 2, footY + 48, RareTheme.textMuted)

        // Content
        graphics.nextStratum()
        val contentX = sideX + RareTheme.sidebarW + 8
        val contentY = sideY + 6
        val contentW = winX + winW - contentX - 8
        val contentH = sideH - 12
        Draw.panel(graphics, contentX - 4, contentY - 4, contentW + 8, contentH + 8, RareTheme.bgRaised, RareTheme.border)
        page().render(graphics, font, contentX, contentY, contentW, contentH, mouseX, mouseY)
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        val winX = 16
        val winY = 12
        val winW = width - 32
        val winH = height - 24

        // Close
        if (event.button() == 0 && Draw.hit(event.x(), event.y(), winX + winW - 18, winY + 6, 14, 14)) {
            onClose()
            return true
        }

        // Sidebar nav
        val sideX = winX + 2
        val sideY = winY + RareTheme.headerH + 2
        var navY = sideY + 22
        if (event.button() == 0) {
            for (nav in NavSection.entries) {
                if (Draw.hit(event.x(), event.y(), sideX + 6, navY, RareTheme.sidebarW - 12, 18)) {
                    section = nav
                    return true
                }
                navY += 22
            }
        }

        val contentX = sideX + RareTheme.sidebarW + 8
        val contentY = sideY + 6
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
        val sideX = winX + 2
        val sideY = winY + RareTheme.headerH + 2
        val contentX = sideX + RareTheme.sidebarW + 8
        val contentY = sideY + 6
        val contentW = winX + winW - contentX - 8
        val contentH = winH - RareTheme.headerH - 16
        if (page().mouseScrolled(mouseX, mouseY, scrollX, scrollY, contentX, contentY, contentW, contentH)) {
            return true
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY)
    }
}
