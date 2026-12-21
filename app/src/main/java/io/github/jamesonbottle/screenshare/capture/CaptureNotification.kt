package io.github.jamesonbottle.screenshare.capture

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import io.github.jamesonbottle.screenshare.R

object CaptureNotification {
    const val ID = 1
    const val ACTION_STOP = "io.github.jamesonbottle.screenshare.STOP"
    private const val CHANNEL = "capture"

    fun build(context: Context): Notification {
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val stop = PendingIntent.getService(
            context,
            0,
            Intent(context, ScreenCaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val icon = Icon.createWithResource(context, android.R.drawable.ic_menu_share)
        return Notification.Builder(context, CHANNEL)
            .setSmallIcon(icon)
            .setContentTitle(context.getString(R.string.notification_title))
            .setOngoing(true)
            .addAction(Notification.Action.Builder(icon, context.getString(R.string.notification_stop), stop).build())
            .build()
    }
}
