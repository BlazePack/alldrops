package com.blazepack.alldrops.detect

import com.blazepack.alldrops.AllDropsClient
import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.HistoryEntry
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore
import com.blazepack.alldrops.progress.SettingsStore
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents
import net.minecraft.client.Minecraft
import java.util.regex.Pattern

/**
 * Chat-based rare drop detection.
 * Patterns inspired by Skyblocker / ravenAddons / SkyHanni (reimplemented).
 */
object DropDetector {
    // Colorless Magic Find style: RARE / VERY RARE / CRAZY RARE / INSANE DROP!
    private val MAGIC_FIND: Pattern = Pattern.compile(
        "^(?!.*:)(?:RARE|VERY RARE|CRAZY RARE|INSANE) DROP!\\s+\\(?(?<item>.+?)\\)?(?:\\s+\\(\\+\\d+%? .*Magic Find\\))?$",
    )

    // Dye: WOW! [RANK] Player found a/an X Dye!
    private val DYE_WOW: Pattern = Pattern.compile(
        "^WOW! (?:\\[[A-Z+]+] )?(?<player>[A-Za-z0-9_]+) found (?:a|an) (?<dye>[A-Za-z ]+ Dye)(?: #[\\d,]+)?!$",
    )

    // Farming: RARE CROP! / VERY RARE CROP!
    private val RARE_CROP: Pattern = Pattern.compile(
        "^(?:VERY )?RARE CROP! (?<crop>.+?)(?: \\(.*)?$",
    )

    // Pets
    private val PET_DROP: Pattern = Pattern.compile(
        "^PET DROP! (?<pet>.+?)(?: \\(.*)?$",
    )

    fun register() {
        ClientReceiveMessageEvents.GAME.register { message, overlay ->
            if (overlay) return@register
            onChat(message.string)
        }
        AllDropsClient.LOGGER.info("DropDetector registered")
    }

    fun onChat(raw: String) {
        val text = stripFormatting(raw).trim()
        if (text.isEmpty()) return

        matchMagicFind(text)
            ?: matchDye(text)
            ?: matchCrop(text)
            ?: matchPet(text)
    }

    private fun matchMagicFind(text: String): Boolean? {
        val m = MAGIC_FIND.matcher(text)
        if (!m.matches()) return null
        val item = m.group("item") ?: return false
        complete(item, "magic_find")
        return true
    }

    private fun matchDye(text: String): Boolean? {
        val m = DYE_WOW.matcher(text)
        if (!m.matches()) return null
        val player = m.group("player")
        val local = Minecraft.getInstance().user.name
        if (!player.equals(local, ignoreCase = true)) return false
        val dye = m.group("dye") ?: return false
        complete(dye, "dye_wow")
        return true
    }

    private fun matchCrop(text: String): Boolean? {
        val m = RARE_CROP.matcher(text)
        if (!m.matches()) return null
        var crop = m.group("crop") ?: return false
        // Strip trailing overbloom / donation suffixes already mostly handled; trim leftovers
        crop = crop.replace(Regex("\\s+\\(.*"), "").trim()
        complete(crop, "rare_crop")
        return true
    }

    private fun matchPet(text: String): Boolean? {
        val m = PET_DROP.matcher(text)
        if (!m.matches()) return null
        val pet = m.group("pet") ?: return false
        complete(pet.trim(), "pet_drop")
        return true
    }

    private fun complete(displayName: String, source: String) {
        if (!SettingsStore.settings.trackingEnabled) return
        val entry = DropCatalog.resolveByChatName(displayName)
        if (entry == null) {
            AllDropsClient.LOGGER.debug("Untracked rare drop ({}): {}", source, displayName)
            return
        }
        val first = ProgressStore.markObtained(entry.safeId)
        DropHistoryStore.record(
            HistoryEntry(
                id = entry.safeId,
                name = entry.safeName,
                category = entry.safeCategory,
                rarity = entry.safeRarity,
                source = source,
                at = System.currentTimeMillis(),
                estimatedValue = PriceStore.get(entry.safeId),
            ),
        )
        if (first) {
            AllDropsClient.LOGGER.info("New collection unlock: {} ({})", entry.safeName, entry.safeId)
            // TODO: toast + particles when notificationsEnabled
        }
    }

    private fun stripFormatting(s: String): String =
        s.replace(Regex("§."), "")
}
