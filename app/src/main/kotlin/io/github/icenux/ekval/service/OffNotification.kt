package io.github.icenux.ekval.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import io.github.icenux.ekval.MainActivity
import io.github.icenux.ekval.R

/**
 * After the effect is turned off from the service notification, that notification goes away
 * with the service. This one takes its place so the effect can be turned on again from the
 * same spot; it can be swiped away and disappears on its own after a while.
 */
object OffNotification {
    private const val ID = 2
    private const val TIMEOUT_MS = 60 * 60 * 1000L

    fun show(context: Context) {
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(context, EqService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notification_off_title))
            .setContentText(context.getString(R.string.notification_off_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setTimeoutAfter(TIMEOUT_MS)
            .setOnlyAlertOnce(true)
            .addAction(
                Notification.Action.Builder(
                    null,
                    context.getString(R.string.notification_action_turn_on),
                    SwitchReceiver.turnOnIntent(context)
                ).build()
            )
            .build()
        EqService.createChannel(context)
        context.getSystemService(NotificationManager::class.java).notify(ID, notification)
    }

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(ID)
    }
}
