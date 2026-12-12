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
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.minecraft.client.Minecraft
import org.slf4j.LoggerFactory

object AllDropsClient : ClientModInitializer {
    val LOGGER = LoggerFactory.getLogger("AllDrops")

    override fun onInitializeClient() {
        SettingsStore.load()
        DropCatalog.load()
        DropOdds.load()
        DropRates.load()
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
