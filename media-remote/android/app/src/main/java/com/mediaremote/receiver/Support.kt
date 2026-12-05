package com.mediaremote.receiver

import android.content.Context
import android.service.notification.NotificationListenerService
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom

/**
 * Exists only so the user can grant "notification access", which Android
 * requires before an app may read and control other apps' media sessions.
 */
class MediaListener : NotificationListenerService()

/** Six-digit pairing PIN, stored on the tablet. A new PIN disconnects old phones. */
object Pin {
    private const val PREFS = "remote"
    private const val KEY = "pin"

    fun get(ctx: Context): String {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY, null) ?: regenerate(ctx)
    }

    fun regenerate(ctx: Context): String {
        val pin = SecureRandom().nextInt(1_000_000).toString().padStart(6, '0')
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, pin).apply()
        return pin
    }
}

object Net {
    /** The tablet's IPv4 address on Wi-Fi (or on its own hotspot), if any. */
    fun localIp(): String? {
        val ifaces = try {
            NetworkInterface.getNetworkInterfaces()?.toList() ?: return null
        } catch (e: Exception) {
            return null
        }
        val candidates = ifaces
            .filter { it.isUp && !it.isLoopback }
            .flatMap { iface ->
                iface.inetAddresses.toList()
                    .filterIsInstance<Inet4Address>()
                    .filter { !it.isLoopbackAddress }
                    .map { iface.name to (it.hostAddress ?: "") }
            }
            .filter { it.second.isNotEmpty() }
        return (candidates.firstOrNull { it.first.startsWith("wlan") }
            ?: candidates.firstOrNull { it.first.startsWith("ap") || it.first.startsWith("swlan") }
            ?: candidates.firstOrNull { !it.first.startsWith("rmnet") }
            ?: candidates.firstOrNull())?.second
    }

    fun remoteUrl(ip: String, pin: String) = "http://$ip:${RemoteService.PORT}/#pin=$pin"
}
