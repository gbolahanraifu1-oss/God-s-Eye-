// language: Kotlin, file: NotifSender.kt, target: Android (rat-apk)
package com.godseye.rat

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build

object NotifSender {
    private const val CHANNEL_ID = "ge_notif"
    private const val NOTIF_ID_BASE = 0x7000
    private var nextId = NOTIF_ID_BASE

    private fun ensureChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID, "Notifications", NotificationManager.IMPORTANCE_HIGH
                )
                nm.createNotificationChannel(ch)
            }
        }
    }

    fun send(
        ctx: Context, title: String, body: String,
        ticker: String, pkg: String, bigText: Boolean
    ) {
        ensureChannel(ctx)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val launch = ctx.packageManager.getLaunchIntentForPackage(pkg)
        val pi = if (launch != null) {
            PendingIntent.getActivity(
                ctx, 0, launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else null

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            Notification.Builder(ctx, CHANNEL_ID)
        else
            @Suppress("DEPRECATION") Notification.Builder(ctx)

        builder.setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
        if (ticker.isNotBlank()) builder.setTicker(ticker)
        if (pi != null) builder.setContentIntent(pi)
        if (bigText) builder.setStyle(Notification.BigTextStyle().bigText(body))

        val id = nextId++
        if (nextId > NOTIF_ID_BASE + 255) nextId = NOTIF_ID_BASE
        nm.notify(id, builder.build())
    }

    fun cancel(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        for (i in NOTIF_ID_BASE until NOTIF_ID_BASE + 256) {
            nm.cancel(i)
        }
    }
}