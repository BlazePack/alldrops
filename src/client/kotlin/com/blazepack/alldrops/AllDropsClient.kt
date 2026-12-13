package com.blazepack.alldrops

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.catalog.DropOdds
import com.blazepack.alldrops.detect.DropDetector
import com.blazepack.alldrops.gui.RareTrackScreen
import com.blazepack.alldrops.progress.DropHistoryStore
import com.blazepack.alldrops.progress.PriceStore
import com.blazepack.alldrops.progress.ProgressStore
import com.blazepack.alldrops.progress.SettingsStore
import com.blazepack.alldrops.rates.DropRates
import com.blazepack.alldrops.core.SaveFormat
import com.blazepack.alldrops.rates.RemoteData
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.loader.api.FabricLoader
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.minecraft.client.Minecraft
import org.slf4j.LoggerFactory

object AllDropsClient : ClientModInitializer {
    val LOGGER = LoggerFactory.getLogger("AllDrops")

    /** The mod's own version from fabric.mod.json, e.g. "0.1.0". */
    val VERSION: String by lazy {
        FabricLoader.getInstance().getModContainer("alldrops")
            .map { it.metadata.version.friendlyString }.orElse("dev")
    }

    /** Sent with every web request so services can tell who is calling. */
    val USER_AGENT: String get() = "AllDrops/$VERSION (Fabric rare-drop tracker; +https://github.com/BlazePack/alldrops)"

    override fun onInitializeClient() {
        backupSaves()
        SettingsStore.load()
        DropCatalog.load()
        DropOdds.load()
        DropRates.load()
        RemoteData.start()
        DropHistoryStore.load()
        ProgressStore.migrateIds(DropCatalog.renamedIds)
        DropHistoryStore.migrateIds(DropCatalog.renamedIds)
        PriceStore.load()
        DropDetector.register()
        registerCommands()
        LOGGER.info(
            "RareTrack ready — {} catalog entries across {} categories",
            DropCatalog.entryCount(),
            DropCatalog.categoryCount(),
        )
    }

    /** One copy of the save files per day in config/alldrops/backups, newest 7 days kept. */
    private fun backupSaves() {
        val dir = FabricLoader.getInstance().configDir.resolve("alldrops")
        SaveFormat.dailyBackup(
            dir.resolve("backups"),
            listOf("progress.json", "history.json", "settings.json").map(dir::resolve),
        )?.let { LOGGER.info("Backed up save files to {}", it) }
    }

    private fun registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            val open = ClientCommands.literal("alldrops").executes {
                openUi()
                1
            }
            dispatcher.register(open)
            dispatcher.register(ClientCommands.literal("raretrack").executes {
                openUi()
                1
            })
        }
    }

    private fun openUi() {
        val mc = Minecraft.getInstance()
        mc.execute {
            mc.setScreenAndShow(RareTrackScreen())
        }
    }
}
