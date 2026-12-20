package io.github.icenux.ekval.service

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.net.toUri
import io.github.icenux.ekval.MainActivity
import io.github.icenux.ekval.R
import io.github.icenux.ekval.app
import io.github.icenux.ekval.data.model.OutputDevice
import io.github.icenux.ekval.data.model.OutputType
import io.github.icenux.ekval.ui.Routes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * The foreground service that keeps the effects alive while other apps play. It runs exactly
 * while the main switch is on and stops itself when the switch goes off.
 */
class EqService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val sessionReceiver = SessionReceiver()

    /** False when the system refused to let the service run in the foreground. */
    private var running = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel(this)
        val notification = notification(app.outputs.output.value, app.backend.state.value.hasFailure)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                // Android 13 has no service types that need declaring; the plain call is enough there.
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: ForegroundServiceStartNotAllowedException) {
            // The system restarts a stopped service in the background, where it may refuse the
            // foreground. Without it the effects would be dropped at any moment, so stop instead.
            refused(this, e)
            stopSelf()
            return
        }
        running = true
        // Most players send the session broadcasts without naming a receiver, and those only
        // reach receivers registered at run time.
        registerReceiver(sessionReceiver, SessionReceiver.filter(), Context.RECEIVER_EXPORTED)
        app.outputs.start()
        OffNotification.cancel(this)
        app.serviceRunning.value = true
        app.serviceStartedAt.value = System.currentTimeMillis()
        scope.launch {
            combine(app.settings.settings, app.outputs.output, app.backend.state) { settings, output, backend ->
                Triple(settings.enabled, output, backend.hasFailure)
            }
                .distinctUntilChanged()
                .collect { (enabled, output, failed) ->
                    if (enabled) {
                        getSystemService(NotificationManager::class.java)
                            .notify(NOTIFICATION_ID, notification(output, failed))
                    } else {
                        stopSelf()
                    }
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        if (!running) {
            super.onDestroy()
            return
        }
        running = false
        app.serviceRunning.value = false
        app.serviceStartedAt.value = null
        app.outputs.stop()
        unregisterReceiver(sessionReceiver)
        scope.cancel()
        super.onDestroy()
    }

    /** When the effect cannot be attached, the notification says so and opens Device compatibility. */
    private fun notification(output: OutputDevice, failed: Boolean): Notification {
        val target = Intent(this, MainActivity::class.java)
        if (failed) target.setAction(Intent.ACTION_VIEW).setData((Routes.DEEP_LINK_BASE + Routes.COMPATIBILITY).toUri())
        val open = PendingIntent.getActivity(
            this,
            0,
            target,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = if (failed) {
            getString(R.string.notification_failed_text)
        } else {
            getString(R.string.notification_service_text, output.name ?: getString(output.type.labelRes))
        }
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(
                getString(if (failed) R.string.eq_not_attached_title else R.string.notification_service_title)
            )
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .addAction(
                Notification.Action.Builder(
                    null,
                    getString(R.string.notification_action_turn_off),
                    SwitchReceiver.turnOffIntent(this)
                ).build()
            )
            .build()
    }

    companion object {
        private const val TAG = "EqService"
        const val CHANNEL_ID = "service"
        private const val NOTIFICATION_ID = 1

        /** Creates the notification channel; the settings page links to it even before the service ran. */
        fun createChannel(context: Context) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_service),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_service_description)
                setShowBadge(false)
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        /**
         * Starts the service. Returns false when the system does not allow starting a
         * foreground service right now (the app is in the background without an exemption).
         */
        fun start(context: Context): Boolean = try {
            context.startForegroundService(Intent(context, EqService::class.java))
            true
        } catch (e: ForegroundServiceStartNotAllowedException) {
            context.app.log.add("service start refused: ${e.javaClass.simpleName}")
            Log.w(TAG, "the system refused to start the service")
            false
        }

        /**
         * Starts the service; when the system refuses, the main switch goes off and the
         * notification for turning it on again appears, so the app and the tile show what plays.
         */
        suspend fun startOrSwitchOff(context: Context) {
            if (!start(context)) switchOff(context)
        }

        private suspend fun switchOff(context: Context) {
            val app = context.app
            app.settings.update { it.copy(enabled = false) }
            OffNotification.show(app)
        }

        private fun refused(service: EqService, e: Exception) {
            val app = service.app
            app.log.add("service start refused: ${e.javaClass.simpleName}")
            Log.w(TAG, "the system refused the foreground")
            app.scope.launch { switchOff(app) }
        }
    }
}

val OutputType.labelRes: Int
    get() = when (this) {
        OutputType.SPEAKER -> R.string.output_speaker
        OutputType.WIRED -> R.string.output_wired
        OutputType.USB -> R.string.output_usb
        OutputType.BLUETOOTH -> R.string.output_bluetooth
    }
