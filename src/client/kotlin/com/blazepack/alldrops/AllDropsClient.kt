package com.blazepack.alldrops

import com.blazepack.alldrops.catalog.DropCatalog
import com.blazepack.alldrops.detect.DropDetector
import com.blazepack.alldrops.gui.CollectionScreen
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.minecraft.client.Minecraft
import org.slf4j.LoggerFactory

object AllDropsClient : ClientModInitializer {
    val LOGGER = LoggerFactory.getLogger("AllDrops")

    override fun onInitializeClient() {
        DropCatalog.load()
        DropDetector.register()
        registerCommands()
        LOGGER.info(
            "AllDrops ready — {} catalog entries across {} categories",
            DropCatalog.entryCount(),
            DropCatalog.categoryCount(),
        )
    }

    private fun registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            dispatcher.register(
                ClientCommands.literal("alldrops").executes {
                    val mc = Minecraft.getInstance()
                    mc.execute {
                        mc.setScreenAndShow(CollectionScreen())
                    }
                    1
                },
            )
        }
    }
}
