package com.blazepack.alldrops.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HypixelServerTest {
    @Test
    fun `hypixel addresses`() {
        for (a in listOf("hypixel.net", "mc.hypixel.net", "MC.Hypixel.NET:25565", "alpha.hypixel.net", "mc.hypixel.net.")) {
            assertTrue(HypixelServer.isHypixel(a), a)
        }
    }

    @Test
    fun `other addresses`() {
        for (a in listOf(null, "", "localhost", "notHypixel.net", "hypixel.net.evil.com", "fakehypixel.net", "[::1]:25565", "127.0.0.1")) {
            assertFalse(HypixelServer.isHypixel(a), a.toString())
        }
    }
}
