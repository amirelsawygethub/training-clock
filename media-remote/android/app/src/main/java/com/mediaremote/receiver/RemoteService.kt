package com.mediaremote.receiver

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log

/** Foreground service that keeps the remote's web server alive while the tablet plays media. */
class RemoteService : Service() {
    private var server: HttpServer? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground()
        if (server == null) {
            try {
                server = HttpServer(PORT, Router(this)::handle).also { it.start() }
                acquireLocks()
                running = true
                lastError = null
            } catch (e: Exception) {
                Log.e(TAG, "Could not start server", e)
                lastError = "Could not open port $PORT: ${e.message}"
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        server?.stop()
        server = null
        running = false
        wifiLock?.takeIf { it.isHeld }?.release()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Remote server", NotificationManager.IMPORTANCE_LOW),
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val ip = Net.localIp()
        val text = if (ip != null) "Remote address: $ip:$PORT" else "Waiting for Wi-Fi"
        val n: Notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_remote)
            .setContentTitle("Media Remote is on")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, n)
        }
    }

    @Suppress("DEPRECATION")
    private fun acquireLocks() {
        // Keep Wi-Fi and the CPU awake so the remote still responds when the tablet screen is off.
        val wm = applicationContext.getSystemService(WifiManager::class.java)
        wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "MediaRemote:wifi").apply {
            setReferenceCounted(false)
            acquire()
        }
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MediaRemote:server").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    companion object {
        const val PORT = 8765
        private const val CHANNEL = "remote"
        private const val NOTIFICATION_ID = 1
        private const val TAG = "RemoteService"

        @Volatile var running = false
        @Volatile var lastError: String? = null

        fun start(ctx: Context) = ctx.startForegroundService(Intent(ctx, RemoteService::class.java))
        fun stop(ctx: Context) = ctx.stopService(Intent(ctx, RemoteService::class.java))
    }
}
