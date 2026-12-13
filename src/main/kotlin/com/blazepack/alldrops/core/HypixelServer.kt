package com.blazepack.alldrops.core

/** Decides whether a server address belongs to Hypixel, so drops are only counted there. */
object HypixelServer {
    /**
     * True for `hypixel.net` and any subdomain (`mc.hypixel.net`, `alpha.hypixel.net`), with or
     * without a port, in any case. Null or blank (singleplayer) is false.
     */
    fun isHypixel(address: String?): Boolean {
        if (address.isNullOrBlank()) return false
        var host = address.trim().lowercase()
        if (host.startsWith("[")) return false // IPv6 literal, never Hypixel's name
        host = host.substringBefore(':').trimEnd('.')
        return host == "hypixel.net" || host.endsWith(".hypixel.net")
    }
}
