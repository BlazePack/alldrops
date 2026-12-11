package com.blazepack.alldrops.detect

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.core.ChatDropParser
import com.blazepack.alldrops.core.DropSource
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.HistoryEntry
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore
import com.blazepack.alldrops.progress.SettingsStore
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.minecraft.client.Minecraft

/**
 * Chat-based rare drop detection. Line parsing lives in [ChatDropParser] (pure, unit tested);
 * this object only wires it to the chat event, checks the local player, and records the drop.
 */
object DropDetector {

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
        AllDropsClient.LOGGER.info("DropDetector registered")
    }

    fun onChat(raw: String) {
        if (!SettingsStore.settings.trackingEnabled) return
        val parsed = ChatDropParser.parse(raw) ?: return
        if (parsed.source == DropSource.DYE) {
            val local = Minecraft.getInstance().user?.name ?: return
            if (!parsed.player.equals(local, ignoreCase = true)) return
        }
        complete(parsed.itemName, parsed.source.key)
    }

    private fun complete(displayName: String, source: String) {
        val entry = DropCatalog.resolveByChatName(displayName)
        if (entry == null) {
            AllDropsClient.LOGGER.info("Untracked rare drop ({}): {}", source, displayName)
            return
        }
        val first = ProgressStore.markObtained(entry.safeId)
        DropHistoryStore.record(
            HistoryEntry(
                id = entry.safeId,
                name = entry.safeName,
                category = entry.safeCategory,
                rarity = entry.safeRarity,
                source = entry.safeSources.firstOrNull() ?: source,
                at = System.currentTimeMillis(),
                estimatedValue = PriceStore.get(entry.safeId),
            ),
        )
        if (first) {
            AllDropsClient.LOGGER.info("New collection unlock: {} ({})", entry.safeName, entry.safeId)
            // TODO: toast + particles when notificationsEnabled
        }
    }
}
