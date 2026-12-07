package com.yasinjahantigh.logarhythm.data.download

import java.net.NetworkInterface

fun interface VpnStateProvider {
    fun isVpnActive(): Boolean
}

object JvmVpnStateProvider : VpnStateProvider {
    override fun isVpnActive(): Boolean = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching false
        while (interfaces.hasMoreElements()) {
            val iface = interfaces.nextElement()
            if (!iface.isUp || iface.isLoopback) continue
            val name = iface.name?.lowercase().orEmpty()
            if (name.startsWith("tun") || name.startsWith("wg") || name.startsWith("ppp") || name.startsWith("utun")) {
                return@runCatching true
            }
        }
        false
    }.getOrDefault(false)
}
