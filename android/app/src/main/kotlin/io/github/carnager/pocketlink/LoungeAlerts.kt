package io.github.carnager.pocketlink

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** Only fixed prompts. Tapping one opens Companion, which checks the current TV request. */
internal class LoungeAlerts(private val context: Context) {
    private val notifications = context.getSystemService(NotificationManager::class.java)

    fun show(kind: Int, seconds: Int) {
        val text = when (kind) {
            1 -> "Lounge requests authorization"
            2 -> "Type on your TV"
            else -> return clear()
        }
        val open = context.packageManager.getLaunchIntentForPackage("app.lounge.companion") ?: return clear()
        open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val tap = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE)
        notifications.createNotificationChannel(
            NotificationChannel("lounge", "Lounge TV requests", NotificationManager.IMPORTANCE_HIGH)
        )
        val alert = Notification.Builder(context, "lounge")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(text)
            .setContentText("Tap to open Lounge Companion")
            .setContentIntent(tap)
            .setLocalOnly(true)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setAutoCancel(true)
            .setTimeoutAfter(seconds.coerceIn(1, 45) * 1000L)
            .build()
        notifications.notify("lounge", 0, alert)
    }

    fun clear() = notifications.cancel("lounge", 0)
}
