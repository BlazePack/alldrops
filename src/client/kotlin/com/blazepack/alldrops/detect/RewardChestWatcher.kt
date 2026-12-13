package com.blazepack.alldrops.detect

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.catalog.DropEntry
import com.blazepack.alldrops.core.AcquisitionSource
import com.blazepack.alldrops.core.PendingClaim
import com.blazepack.alldrops.core.RewardChests
import com.blazepack.alldrops.core.SourceContext
import com.blazepack.alldrops.mixin.AbstractContainerScreenAccessor
import com.blazepack.alldrops.progress.SettingsStore
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.component.DataComponents
import net.minecraft.world.inventory.ChestMenu
import net.minecraft.world.item.ItemStack

/**
 * Dungeon reward chests, read from the chest screen itself (not only chat).
 *
 * Clicking "Open Reward Chest" snapshots the catalog items in that chest, with the floor taken
 * from the scoreboard (in the dungeon) or from the run you clicked in Croesus. They are recorded
 * only once the claim is proven: the item appears in your inventory, a "RARE REWARD!" line
 * names it, or Hypixel says it went to your item stash. A click that isn't confirmed within a
 * few seconds (not enough coins, no key, already opened) records nothing.
 */
object RewardChestWatcher {
    private const val CROESUS_RUN_TTL = 5 * 60_000L

    @Volatile
    private var croesusRun: Pair<Long, SourceContext>? = null
    private var pending: PendingClaim? = null
    private var pendingEntries: Map<String, DropEntry> = emptyMap()

    /** Items a claim recorded in the last few seconds, so the matching chat line isn't counted twice. */
    private val recentlyClaimed = HashMap<String, Long>()
    private const val RECENT_MS = 15_000L

    fun register() {
        ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
            try {
                watch(screen)
            } catch (e: Exception) {
                AllDropsClient.LOGGER.warn("Reward chest screen check failed", e)
            }
        }
        ClientTickEvents.END_CLIENT_TICK.register { _ ->
            try {
                tick()
            } catch (e: Exception) {
                AllDropsClient.LOGGER.warn("Reward chest check failed", e)
                pending = null
            }
        }
    }

    private fun watch(screen: net.minecraft.client.gui.screens.Screen) {
        if (screen !is AbstractContainerScreen<*>) return
        if (!DropDetector.onHypixel() || !SettingsStore.settings.trackingEnabled) return
        val title = screen.title.string
        val tier = RewardChests.chestTier(title)
        val croesus = RewardChests.isCroesus(title)
        if (tier == null && !croesus) return
        ScreenMouseEvents.afterMouseClick(screen).register { s, _, consumed ->
            try {
                onClick(s as AbstractContainerScreen<*>, tier, croesus)
            } catch (e: Exception) {
                AllDropsClient.LOGGER.warn("Reward chest click handling failed", e)
            }
            consumed
        }
    }

    private fun onClick(screen: AbstractContainerScreen<*>, tier: String?, croesus: Boolean) {
        val slot = (screen as AbstractContainerScreenAccessor).alldropsHoveredSlot() ?: return
        val stack = slot.item
        if (stack.isEmpty) return
        val name = stack.hoverName.string
        if (croesus) {
            RewardChests.croesusRun(name, lore(stack))?.let {
                croesusRun = System.currentTimeMillis() to it
                AllDropsClient.LOGGER.info("Croesus run selected: {}", AcquisitionSource.dungeon(it.masterMode, it.dungeonFloor ?: 0).label)
            }
            return
        }
        if (!RewardChests.isOpenButton(name)) return

        val menu = screen.menu
        val rows = (menu as? ChestMenu)?.rowCount ?: 6
        val rewards = menu.slots.take(rows * 9)
            .map { it.item }
            .filter { !it.isEmpty && !RewardChests.isOpenButton(it.hoverName.string) }
            .mapNotNull { resolve(it) }
            .distinctBy { it.safeId }
        if (rewards.isEmpty()) {
            AllDropsClient.LOGGER.info("{} chest opened: no tracked items inside", tier)
            return
        }
        val source = chestSource()
        pendingEntries = rewards.associateBy { it.safeId }
        pending = PendingClaim(source, rewards.associate { it.safeId to inventoryCount(it.safeId) }, System.currentTimeMillis())
        AllDropsClient.LOGGER.info("{} chest claim pending ({}): {}", tier, source.label, rewards.joinToString { it.safeId })
    }

    /** Floor for a chest: the dungeon's scoreboard, else the Croesus run clicked in the last 5 minutes. */
    private fun chestSource(): AcquisitionSource {
        val ctx = SourceTracker.current()
        ctx.dungeonFloor?.let { return AcquisitionSource.dungeon(ctx.masterMode, it) }
        croesusRun?.takeIf { System.currentTimeMillis() - it.first < CROESUS_RUN_TTL }?.second?.let { run ->
            return AcquisitionSource.dungeon(run.masterMode, run.dungeonFloor ?: 0)
        }
        return UNKNOWN_FLOOR
    }

    val UNKNOWN_FLOOR = AcquisitionSource(AcquisitionSource.Kind.DUNGEON, "dungeon:unknown", "Dungeon chest (floor unknown)")

    /** Called by chat detection for a "RARE REWARD!" line. @return true if it completed a pending claim. */
    fun onRareReward(entry: DropEntry): Boolean {
        val now = System.currentTimeMillis()
        recentlyClaimed.entries.removeIf { now - it.value > RECENT_MS }
        if (recentlyClaimed.remove(entry.safeId) != null) return true
        val claim = pending ?: return false
        if (!claim.confirm(entry.safeId)) return false
        recordClaimed(entry, claim)
        if (claim.done) pending = null
        return true
    }

    private fun recordClaimed(entry: DropEntry, claim: PendingClaim) {
        DropRecorder.record(entry, claim.source, "reward_chest")
        recentlyClaimed[entry.safeId] = System.currentTimeMillis()
    }

    /** Source to use for a "RARE REWARD!" line that arrived without a chest click we saw. */
    fun fallbackSource(): AcquisitionSource = chestSource()

    fun onChatLine(line: String) {
        val claim = pending ?: return
        if (PendingClaim.isStashMessage(line)) {
            claim.confirmAll().forEach { id -> pendingEntries[id]?.let { recordClaimed(it, claim) } }
            pending = null
        }
    }

    private fun tick() {
        val claim = pending ?: return
        val now = System.currentTimeMillis()
        val counts = pendingEntries.keys.filter(claim::contains).associateWith(::inventoryCount)
        claim.confirmFromInventory(counts).forEach { id -> pendingEntries[id]?.let { recordClaimed(it, claim) } }
        if (claim.done) {
            pending = null
        } else if (claim.expired(now)) {
            AllDropsClient.LOGGER.info("Chest claim not confirmed (no coins/key, or already opened); nothing recorded")
            pending = null
        }
    }

    private fun resolve(stack: ItemStack): DropEntry? =
        RewardChests.lookupName(stack.hoverName.string, lore(stack))?.let(DropCatalog::resolveByChatName)

    private fun lore(stack: ItemStack): List<String> =
        stack.get(DataComponents.LORE)?.lines()?.map { it.string }.orEmpty()

    private fun inventoryCount(id: String): Int {
        val inv = Minecraft.getInstance().player?.inventory ?: return 0
        var n = 0
        for (i in 0 until inv.containerSize) {
            val st = inv.getItem(i)
            if (!st.isEmpty && resolve(st)?.safeId == id) n += st.count
        }
        return n
    }
}
