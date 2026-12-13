package com.blazepack.alldrops.detect

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.core.ChatDropParser
import com.blazepack.alldrops.core.DropSource
import com.blazepack.alldrops.core.HypixelServer
import com.blazepack.alldrops.core.ProfileChat
import com.blazepack.alldrops.core.SourceResolver
import com.blazepack.alldrops.progress.ProgressStore
import com.blazepack.alldrops.progress.SettingsStore
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.minecraft.client.Minecraft

/**
 * Chat-based rare drop detection. Line parsing lives in [ChatDropParser] and source attribution
 * in [SourceResolver] (both pure, unit tested); this object wires them to the chat event, checks
 * the local player and hands the drop to [DropRecorder]. Dungeon reward chests are also read
 * from the chest screen by [RewardChestWatcher]; chat lines that belong to such a claim are
 * merged with it instead of being counted again.
 *
 * Only real drop announcements are counted (RARE DROP!, RARE REWARD!, PET DROP!, RARE CROP!,
 * WOW! … Dye). Buying, trading or crafting an item never produces these lines, so those are
 * never counted as drops.
 */
object DropDetector {
    private const val PROFILE_PAIR_MS = 10_000L
    private var pendingProfileName: Pair<String, Long>? = null
    private var lastProfileIdAt = 0L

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
        RewardChestWatcher.register()
        AllDropsClient.LOGGER.info("DropDetector registered")
    }

    /** True when drops should be counted: on Hypixel, or anywhere if the testing setting is on. */
    fun onHypixel(): Boolean {
        if (SettingsStore.settings.detectOnAnyServer) return true
        return HypixelServer.isHypixel(Minecraft.getInstance().currentServer?.ip)
    }

    fun onChat(raw: String) {
        // Another server (or /tellraw in singleplayer) could print a fake "RARE DROP!" line.
        if (!onHypixel()) return
        if (onProfileLine(raw)) return
        if (!SettingsStore.settings.trackingEnabled) return
        RewardChestWatcher.onChatLine(raw)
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

        if (parsed.source == DropSource.DUNGEON_CHEST) {
            // Part of a chest claim the watcher already saw (or just recorded): merge, don't double count.
            if (RewardChestWatcher.onRareReward(entry)) return
            val source = RewardChestWatcher.fallbackSource()
            DropRecorder.record(entry, source, parsed.source.key, parsed.chest?.let { "$it Chest" })
            return
        }

        val source = SourceResolver.resolve(SourceTracker.current(), entry.safeSubgroup, entry.safeCategory, entry.safeSources)
        DropRecorder.record(entry, source, parsed.source.key)
    }

    /**
     * "Profile ID: …" and "You are playing on profile: Apple" arrive together on joining
     * SkyBlock or switching profiles, in either order. @return true if [raw] was one of them.
     */
    private fun onProfileLine(raw: String): Boolean {
        val now = System.currentTimeMillis()
        ProfileChat.profileId(raw)?.let { id ->
            ProgressStore.switchProfile(id)
            lastProfileIdAt = now
            pendingProfileName?.takeIf { now - it.second < PROFILE_PAIR_MS }?.let { ProgressStore.nameProfile(it.first) }
            pendingProfileName = null
            return true
        }
        ProfileChat.profileName(raw)?.let { name ->
            if (now - lastProfileIdAt < PROFILE_PAIR_MS) {
                ProgressStore.nameProfile(name)
            } else {
                pendingProfileName = name to now
            }
            return true
        }
        return false
    }
}
