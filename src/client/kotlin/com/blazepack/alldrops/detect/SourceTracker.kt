package com.blazepack.alldrops.detect

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.core.SourceContext
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.minecraft.client.Minecraft
import net.minecraft.world.scores.DisplaySlot

/**
 * Reads where the player is when a drop arrives: the sidebar scoreboard (dungeon floor, slayer
 * quest, area) and, for Croesus, the reward screen's title. Nothing here guesses: if the
 * scoreboard is missing or unreadable the context is empty and the drop is recorded as
 * "Unknown source".
 */
object SourceTracker {
    /** Croesus (Dungeon Hub) reward screens are titled after the run, e.g. "Master Mode The Catacombs - Floor V". */
    private val CHEST_TITLE = Regex("""(?<master>Master Mode )?(?:The )?Catacombs - (?:Floor (?<floor>[IVX]+)|(?<entrance>Entrance))""")
    private const val CHEST_TITLE_TTL = 90_000L

    @Volatile
    private var chestContext: Pair<Long, SourceContext>? = null

    fun register() {
        ScreenEvents.AFTER_INIT.register { _, screen, _, _ ->
            try {
                val title = screen.title.string.replace(Regex("§."), "")
                val m = CHEST_TITLE.find(title) ?: return@register
                val floor = if (m.groups["entrance"] != null) 0 else SourceContext.fromRoman(m.groups["floor"]!!.value) ?: return@register
                chestContext = System.currentTimeMillis() to SourceContext(dungeonFloor = floor, masterMode = m.groups["master"] != null)
            } catch (e: Exception) {
                AllDropsClient.LOGGER.debug("Could not read screen title", e)
            }
        }
    }

    /** Current context; a recently opened Croesus run screen wins over the scoreboard. */
    fun current(): SourceContext {
        val now = System.currentTimeMillis()
        val fromScoreboard = try {
            SourceContext.fromScoreboard(sidebarLines())
        } catch (e: Exception) {
            AllDropsClient.LOGGER.debug("Could not read the scoreboard", e)
            SourceContext()
        }
        val chest = chestContext?.takeIf { now - it.first < CHEST_TITLE_TTL }?.second
        return if (!fromScoreboard.inDungeon && chest != null) chest else fromScoreboard
    }

    /** Sidebar lines top to bottom, as plain text (team prefix + suffix, like the vanilla renderer). */
    fun sidebarLines(): List<String> {
        val level = Minecraft.getInstance().level ?: return emptyList()
        val board = level.scoreboard
        val objective = board.getDisplayObjective(DisplaySlot.SIDEBAR) ?: return emptyList()
        return board.listPlayerScores(objective)
            .sortedByDescending { it.value() }
            .map { entry ->
                val team = board.getPlayersTeam(entry.owner())
                if (team == null) entry.ownerName().string
                else team.playerPrefix.string + team.playerSuffix.string
            }
    }
}
