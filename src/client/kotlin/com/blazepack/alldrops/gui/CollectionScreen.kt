package com.blazepack.alldrops.gui

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.progress.ProgressStore
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.components.StringWidget
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.minecraft.util.ARGB

/**
 * Tabbed rare-drop collection book.
 *
 * Minecraft 26.x GUI colors are ARGB — RGB-only ints (alpha 0) render invisible.
 * Use [ARGB.opaque] / [ARGB.color] for every fill and text color.
 */
class CollectionScreen : Screen(Component.literal("AllDrops")) {
    private var tabIndex = 0
    private val tabs: List<String> get() = listOf("overview") + DropCatalog.categories().sorted()

    private lateinit var titleWidget: StringWidget
    private lateinit var progressWidget: StringWidget

    override fun init() {
        clearWidgets()

        titleWidget = StringWidget(Component.literal("AllDrops Collection"), font)
            .also {
                it.setPosition(width / 2 - it.width / 2, 18)
                addRenderableWidget(it)
            }

        progressWidget = StringWidget(
            Component.literal("${ProgressStore.obtainedCount()} / ${DropCatalog.entryCount()} rare drops"),
            font,
        ).also {
            it.setPosition(width / 2 - it.width / 2, 34)
            addRenderableWidget(it)
        }

        // Tab buttons — reliable click targets + guaranteed widget rendering
        var x = 20
        val y = 52
        tabs.forEachIndexed { i, tab ->
            val label = tab.replaceFirstChar { it.titlecase() }
            val btnWidth = (font.width(label) + 16).coerceAtLeast(56)
            val index = i
            addRenderableWidget(
                Button.builder(Component.literal(label)) {
                    tabIndex = index
                    rebuildContentHint()
                }.bounds(x, y, btnWidth, 20).build(),
            )
            x += btnWidth + 6
        }

        addRenderableWidget(
            Button.builder(Component.literal("Done")) {
                onClose()
            }.bounds(width / 2 - 50, height - 28, 100, 20).build(),
        )
    }

    private fun rebuildContentHint() {
        // Force widget list refresh of title/progress; list body is drawn in extractRenderState
        progressWidget.setMessage(
            Component.literal("${ProgressStore.obtainedCount()} / ${DropCatalog.entryCount()} rare drops"),
        )
        progressWidget.setPosition(width / 2 - progressWidget.width / 2, 34)
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int, delta: Float) {
        extractBackground(graphics, mouseX, mouseY, delta)

        // Content panel so the menu reads as a real UI, not just dark overlay
        val panelLeft = 12
        val panelTop = 12
        val panelRight = width - 12
        val panelBottom = height - 12
        graphics.nextStratum()
        graphics.fill(
            panelLeft,
            panelTop,
            panelRight,
            panelBottom,
            ARGB.color(220, 18, 24, 32),
        )
        graphics.outline(
            panelLeft,
            panelTop,
            panelRight - panelLeft,
            panelBottom - panelTop,
            ARGB.opaque(0xE8C87A),
        )

        // Draw list body under the widget strip
        graphics.nextStratum()
        drawBody(graphics)

        // Widgets (title, tabs, done) on top
        super.extractRenderState(graphics, mouseX, mouseY, delta)
    }

    private fun drawBody(graphics: GuiGraphicsExtractor) {
        val active = tabs.getOrNull(tabIndex) ?: "overview"
        var y = 82
        val muted = ARGB.opaque(0xA8B8C8)
        val body = ARGB.opaque(0xD0D8E0)

        if (active == "overview") {
            graphics.text(font, "Progress by category", 28, y, ARGB.opaque(0xE8C87A))
            y += 14
            for (cat in DropCatalog.categories().sorted()) {
                val entries = DropCatalog.entriesIn(cat)
                val got = entries.count { ProgressStore.isObtained(it.safeId) }
                graphics.text(
                    font,
                    "${cat.replaceFirstChar { it.titlecase() }}: $got / ${entries.size}",
                    40,
                    y,
                    body,
                )
                y += 12
                if (y > height - 48) break
            }
        } else {
            val entries = DropCatalog.entriesIn(active)
            graphics.text(
                font,
                "${active.replaceFirstChar { it.titlecase() }} — ${entries.size} tracked",
                28,
                y,
                ARGB.opaque(0xE8C87A),
            )
            y += 14
            for (entry in entries) {
                val obtained = ProgressStore.isObtained(entry.safeId)
                val color = if (obtained) rarityColor(entry.safeRarity) else muted
                val mark = if (obtained) "[+]" else "[ ]"
                graphics.text(font, "$mark ${entry.safeName}", 40, y, color)
                y += 12
                if (y > height - 48) {
                    graphics.text(font, "...", 40, y, muted)
                    break
                }
            }
            if (entries.isEmpty()) {
                graphics.text(font, "No entries in this tab yet.", 40, y, muted)
            }
        }
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        // Buttons handle tab clicks; keep default for widgets
        return super.mouseClicked(event, doubleClick)
    }

    private fun rarityColor(rarity: String): Int = ARGB.opaque(
        when (rarity) {
            "COMMON" -> 0xFFFFFF
            "UNCOMMON" -> 0x55FF55
            "RARE" -> 0x5555FF
            "EPIC" -> 0xAA00AA
            "LEGENDARY" -> 0xFFAA00
            "MYTHIC" -> 0xFF55FF
            "SPECIAL" -> 0xFF5555
            else -> 0xD0D8E0
        },
    )
}
