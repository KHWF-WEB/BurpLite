package com.securitylab.burplite.net

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.securitylab.burplite.model.TransactionStore

class ProxyService : Service() {

    private var server: HttpProxyServer? = null
    private val channelId = "burplite_proxy_channel"

    override fun onCreate() {
        super.onCreate()
        createChannelIfNeeded()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val port = intent?.getIntExtra("port", 8080) ?: 8080
        TransactionStore.listenPort = port

        // POST_NOTIFICATIONS only controls drawer visibility; a foreground service still needs its notification.
        val notification = buildNotification(port)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                1,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(1, notification)
        }

        if (server == null) {
            server = HttpProxyServer(port)
            server?.start()
            instance = server
        }
        return START_STICKY
    }

    override fun onDestroy() {
        server?.stop()
        server = null
        instance = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(port: Int): Notification {
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("BurpLite Proxy يعمل")
            .setContentText("المنفذ: $port")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true)
            .build()
    }

    private fun createChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                channelId, "BurpLite Proxy", NotificationManager.IMPORTANCE_LOW
            )
            mgr.createNotificationChannel(channel)
        }
    }

    companion object {
        /** يُعيد نفس كائن البروكسي الحالي حتى تصل إليه الواجهة (لأجل intercept) */
        var instance: HttpProxyServer? = null
    }
}
