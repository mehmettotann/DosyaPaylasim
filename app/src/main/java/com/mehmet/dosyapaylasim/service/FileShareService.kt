package com.mehmet.dosyapaylasim.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.mehmet.dosyapaylasim.MainActivity
import com.mehmet.dosyapaylasim.data.AppPrefs
import com.mehmet.dosyapaylasim.data.StorageMode
import com.mehmet.dosyapaylasim.server.AuthManager
import com.mehmet.dosyapaylasim.server.FileShareHttpServer
import com.mehmet.dosyapaylasim.storage.DirectFileStorageProvider
import com.mehmet.dosyapaylasim.storage.SafStorageProvider
import com.mehmet.dosyapaylasim.storage.ShareStorageProvider
import com.mehmet.dosyapaylasim.util.NetworkUtils
import com.mehmet.dosyapaylasim.util.ThumbnailLoader

class FileShareService : Service(), ServerStateHolder.ServiceActions {

    private var server: FileShareHttpServer? = null
    private var authManager: AuthManager? = null
    private var wifiLock: WifiManager.WifiLock? = null

    companion object {
        const val ACTION_START = "com.mehmet.dosyapaylasim.ACTION_START"
        const val ACTION_STOP = "com.mehmet.dosyapaylasim.ACTION_STOP"
        private const val CHANNEL_ID = "file_share_server_channel"
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, FileShareService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, FileShareService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServerAndSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                startServer()
            }
        }
        return START_STICKY
    }

    private fun startServer() {
        if (server != null) {
            refreshIp()
            return
        }

        val prefs = AppPrefs(this).load()
        val storage = buildStorageProvider(prefs.storageMode, prefs.safTreeUri)
        if (storage == null || !storage.isAccessible()) {
            ServerStateHolder.update {
                it.copy(
                    isRunning = false,
                    errorMessage = "Seçilen klasöre erişilemiyor. Lütfen yeniden klasör seçin."
                )
            }
            stopSelf()
            return
        }

        val auth = AuthManager(
            initialPinEnabled = prefs.pinEnabled,
            onStateChanged = { newPin, activeSessions ->
                ServerStateHolder.update {
                    it.copy(currentPin = newPin, activeSessions = activeSessions)
                }
                updateNotification()
            }
        )
        authManager = auth

        val httpServer = FileShareHttpServer(
            port = prefs.port,
            storage = storage,
            authManager = auth,
            thumbnailProvider = { item, size ->
                ThumbnailLoader.getJpegBytes(this, storage, item, size)
            },
            onEvent = { msg -> ServerStateHolder.addLog(msg) }
        )

        try {
            httpServer.start()
        } catch (e: Exception) {
            ServerStateHolder.update {
                it.copy(
                    isRunning = false,
                    errorMessage = "Sunucu port ${prefs.port} üzerinde başlatılamadı: ${e.message ?: "Port kullanımda olabilir"}"
                )
            }
            stopSelf()
            return
        }

        server = httpServer
        ServerStateHolder.activeServiceActions = this
        acquireWifiLock()

        val ip = NetworkUtils.getLocalIpAddress()
        ServerStateHolder.update {
            it.copy(
                isRunning = true,
                ipAddress = ip,
                port = prefs.port,
                folderName = storage.displayName(),
                pinEnabled = prefs.pinEnabled,
                currentPin = auth.getCurrentPin(),
                activeSessions = 0,
                errorMessage = null
            )
        }
        ServerStateHolder.addLog(
            "Paylaşım başlatıldı (${storage.displayName()}) • Port ${prefs.port}"
        )

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildStorageProvider(mode: StorageMode, safUriStr: String?): ShareStorageProvider? {
        return when (mode) {
            StorageMode.DIRECT_DOWNLOADS -> {
                val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                DirectFileStorageProvider(downloads, "İndirilenler (Downloads)")
            }
            StorageMode.SAF -> {
                val uri = safUriStr?.let { runCatching { Uri.parse(it) }.getOrNull() } ?: return null
                SafStorageProvider(this, uri)
            }
        }
    }

    private fun stopServerAndSelf() {
        ServerStateHolder.activeServiceActions = null
        server?.stop()
        server = null
        authManager = null
        releaseWifiLock()
        ServerStateHolder.update {
            it.copy(
                isRunning = false,
                activeSessions = 0
            )
        }
        ServerStateHolder.addLog("Paylaşım durduruldu")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    override fun onDestroy() {
        ServerStateHolder.activeServiceActions = null
        server?.stop()
        server = null
        releaseWifiLock()
        ServerStateHolder.update { it.copy(isRunning = false, activeSessions = 0) }
        super.onDestroy()
    }

    override fun regeneratePin() {
        authManager?.regeneratePin()
        ServerStateHolder.addLog("Yeni tek seferlik PIN üretildi")
    }

    override fun revokeAllSessions() {
        authManager?.revokeAllSessions()
        ServerStateHolder.addLog("Tüm cihazların bağlantısı kesildi")
    }

    override fun setPinEnabled(enabled: Boolean) {
        authManager?.setPinEnabled(enabled)
        AppPrefs(this).savePinEnabled(enabled)
        ServerStateHolder.addLog(if (enabled) "Tek seferlik PIN koruması açıldı" else "PIN koruması kapatıldı")
        updateNotification()
    }

    override fun refreshIp() {
        val ip = NetworkUtils.getLocalIpAddress()
        ServerStateHolder.update { it.copy(ipAddress = ip) }
        updateNotification()
    }

    private fun acquireWifiLock() {
        runCatching {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm.createWifiLock(mode, "DosyaPaylasim:WifiLock").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseWifiLock() {
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        wifiLock = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Dosya Paylaşım Sunucusu",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Yerel ağ dosya paylaşımı çalışırken gösterilir"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun updateNotification() {
        if (server == null) return
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val state = ServerStateHolder.state.value
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, FileShareService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this, 1, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val urlText = state.baseUrl ?: "Wi-Fi bekleniyor (Port ${state.port})"
        val contentText = if (state.pinEnabled && state.currentPin.isNotBlank()) {
            "$urlText  •  PIN: ${NetworkUtils.formatPin(state.currentPin)}"
        } else {
            urlText
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Dosya Paylaşımı Aktif (${state.folderName})")
            .setContentText(contentText)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Durdur", stopPending)
            .build()
    }
}
