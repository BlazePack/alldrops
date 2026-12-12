package com.blazepack.alldrops.detect

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.catalog.DropEntry
import com.blazepack.alldrops.core.AcquisitionSource
import com.blazepack.alldrops.core.DedupeWindow
import com.blazepack.alldrops.core.Rarity
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.HistoryEntry
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore
import com.blazepack.alldrops.progress.SettingsStore
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvents

/**
 * The one place a drop becomes a collection entry + history row. Chat detection and the reward
 * chest watcher both call [record], so de-duplication, profile tagging and notifications behave
 * the same for every source.
 */
object DropRecorder {
    private val dedupe = DedupeWindow()

    /** @return false if it was a duplicate and nothing was recorded. */
    fun record(entry: DropEntry, source: AcquisitionSource, method: String, detail: String? = null): Boolean {
        val now = System.currentTimeMillis()
        if (!dedupe.accept(entry.safeId, source.key, now)) {
            AllDropsClient.LOGGER.info("Ignored duplicate {} ({}) via {}", entry.safeId, source.label, method)
            return false
        }
        val first = ProgressStore.markObtained(entry.safeId)
        val price = PriceStore.get(entry.safeId)
        DropHistoryStore.record(
            HistoryEntry(
                id = entry.safeId,
                name = entry.safeName,
                category = entry.safeCategory,
                rarity = entry.safeRarity,
                source = if (detail != null) "${source.label} · $detail" else source.label,
                at = now,
                estimatedValue = price,
                sourceKey = source.key,
                method = method,
                profile = ProgressStore.activeProfileId,
            ),
        )
        AllDropsClient.LOGGER.info("Recorded {} from {} via {}", entry.safeId, source.label, method)
        notify(entry, source, first, price)
        return true
    }

    private fun notify(entry: DropEntry, source: AcquisitionSource, first: Boolean, price: Double) {
        val settings = SettingsStore.settings
        if (!settings.notificationsEnabled && !settings.soundEnabled) return
        val mc = Minecraft.getInstance()
        mc.execute {
            try {
                if (settings.notificationsEnabled) {
                    val count = ProgressStore.get(entry.safeId)?.count ?: 1
                    val color = when (Rarity.parse(entry.safeRarity)) {
                        Rarity.MYTHIC -> "§d"
                        Rarity.LEGENDARY -> "§6"
                        Rarity.EPIC -> "§5"
                        Rarity.RARE -> "§9"
                        Rarity.UNCOMMON -> "§a"
                        else -> "§f"
                    }
                    val value = if (price > 0) " §7· §6${PriceStore.format(price)}" else ""
                    val tag = if (first) " §a§lNEW!" else " §7(#$count)"
                    mc.player?.sendSystemMessage(
                        Component.literal("§d[RareTrack] $color${entry.safeName}§7 · ${source.label}$value$tag"),
                    )
                }
                if (settings.soundEnabled) {
                    mc.soundManager.play(SimpleSoundInstance.forUI(if (first) SoundEvents.UI_TOAST_CHALLENGE_COMPLETE else SoundEvents.PLAYER_LEVELUP, 1.2f))
                }
            } catch (e: Exception) {
                AllDropsClient.LOGGER.debug("Drop notification failed", e)
            }
        }
    }
}
