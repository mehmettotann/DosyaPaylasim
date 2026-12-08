package com.mehmet.dosyapaylasim.util

import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale

object NetworkUtils {
    /**
     * Finds the device's local LAN / Wi-Fi / Hotspot IPv4 address.
     * Prioritizes wlan/ap/eth interfaces over mobile data interfaces.
     */
    fun getLocalIpAddress(): String? {
        val candidates = mutableListOf<Pair<Int, String>>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                val name = iface.name.lowercase(Locale.US)
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        val priority = when {
                            name.startsWith("wlan") -> 1
                            name.startsWith("ap") || name.startsWith("swlan") -> 2
                            name.startsWith("eth") || name.startsWith("en") -> 3
                            name.startsWith("rndis") || name.startsWith("usb") -> 4
                            ip.startsWith("192.168.") || ip.startsWith("10.") -> 5
                            else -> 10
                        }
                        candidates.add(priority to ip)
                    }
                }
            }
        }
        return candidates.minByOrNull { it.first }?.second
    }

    fun formatPin(pin: String): String {
        return if (pin.length == 6) "${pin.substring(0, 3)} ${pin.substring(3)}" else pin
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }
}
