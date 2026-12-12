package com.blazepack.alldrops.detect

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.core.ChatDropParser
import com.blazepack.alldrops.core.DedupeWindow
import com.blazepack.alldrops.core.DropSource
import com.blazepack.alldrops.core.SourceResolver
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.HistoryEntry
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore
import com.blazepack.alldrops.progress.SettingsStore
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.minecraft.client.Minecraft

/**
 * Chat-based rare drop detection. Line parsing lives in [ChatDropParser] and source attribution
 * in [SourceResolver] (both pure, unit tested); this object wires them to the chat event, checks
 * the local player, de-duplicates, and records the drop with its source.
 *
 * Only real drop announcements are counted (RARE DROP!, RARE REWARD!, PET DROP!, RARE CROP!,
 * WOW! … Dye). Buying, trading or crafting an item never produces these lines, so those are
 * never counted as drops.
 */
object DropDetector {
    private val dedupe = DedupeWindow()

    fun register() {
        ClientReceiveMessageEvents.GAME.register { message, overlay ->
            if (overlay) return@register
            try {
                onChat(message.string)
            } catch (e: Exception) {
                // Never let a parsing bug break the chat pipeline.
                AllDropsClient.LOGGER.warn("Drop detection failed for a chat line", e)
            }
        }
        SourceTracker.register()
        AllDropsClient.LOGGER.info("DropDetector registered")
    }

    fun onChat(raw: String) {
        if (!SettingsStore.settings.trackingEnabled) return
        val parsed = ChatDropParser.parse(raw) ?: return
        // Broadcast formats name the finder: only count our own drops.
        if (parsed.player != null) {
            val local = Minecraft.getInstance().user.name
            if (!parsed.player.equals(local, ignoreCase = true)) return
        }
        val entry = DropCatalog.resolveByChatName(parsed.itemName)
        if (entry == null) {
            AllDropsClient.LOGGER.info("Untracked rare drop ({}): {}", parsed.source.key, parsed.itemName)
            return
        }

        val ctx = SourceTracker.current()
        val source = SourceResolver.resolve(ctx, entry.safeSubgroup, entry.safeCategory, entry.safeSources)
        val now = System.currentTimeMillis()
        if (!dedupe.accept(entry.safeId, source.key, now)) {
            AllDropsClient.LOGGER.info("Ignored duplicate drop line for {} ({})", entry.safeId, source.label)
            return
        }

        val first = ProgressStore.markObtained(entry.safeId)
        DropHistoryStore.record(
            HistoryEntry(
                id = entry.safeId,
                name = entry.safeName,
                category = entry.safeCategory,
                rarity = entry.safeRarity,
                source = if (parsed.source == DropSource.DUNGEON_CHEST && parsed.chest != null) "${source.label} · ${parsed.chest} Chest" else source.label,
                at = now,
                estimatedValue = PriceStore.get(entry.safeId),
                sourceKey = source.key,
                method = parsed.source.key,
            ),
        )
        AllDropsClient.LOGGER.info("Recorded {} from {} ({})", entry.safeId, source.label, parsed.source.key)
        if (first) {
            AllDropsClient.LOGGER.info("New collection unlock: {} ({})", entry.safeName, entry.safeId)
        }
    }
}
