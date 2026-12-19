package com.godseye.generator

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder

class BuildMonitorService : Service() {

    companion object {
        private const val CHANNEL_ID = "ge_build"
        private const val NOTIF_ID   = 0x600D
        private const val EXTRA_BOT  = "bot_id"
        private const val EXTRA_CONN = "connected"

        fun start(ctx: Context, botId: String) {
            val i = Intent(ctx, BuildMonitorService::class.java)
                .putExtra(EXTRA_BOT, botId)
                .putExtra(EXTRA_CONN, false)
            ctx.startForegroundService(i)
        }

        fun updateConnected(ctx: Context, botId: String) {
            val i = Intent(ctx, BuildMonitorService::class.java)
                .putExtra(EXTRA_BOT, botId)
                .putExtra(EXTRA_CONN, true)
            ctx.startForegroundService(i)
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, BuildMonitorService::class.java))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val botId = intent?.getStringExtra(EXTRA_BOT) ?: ""
        val connected = intent?.getBooleanExtra(EXTRA_CONN, false) ?: false
        showNotification(botId, connected)
        // keep service alive while waiting; stop itself when connected and tapped
        return START_STICKY
    }

    private fun showNotification(botId: String, connected: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "Build Monitor",
                NotificationManager.IMPORTANCE_LOW)
            nm.createNotificationChannel(ch)
        }

        val tapIntent = Intent(this, BuilderActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(this, 0, tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val title = if (connected) "✓ Bot connected" else "⏳ Waiting for bot..."
        val text  = if (connected) "Tap to open bot functions"
                    else "bot: $botId — install the APK and wait"

        val n = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION") Notification.Builder(this)
        }
        n.setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(!connected)
            .setContentIntent(pi)

        startForeground(NOTIF_ID, n.build())

        if (connected) {
            // auto-dismiss shortly after showing connected state
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                stopForeground(true)
                stopSelf()
            }, 60_000)
        }
    }
}