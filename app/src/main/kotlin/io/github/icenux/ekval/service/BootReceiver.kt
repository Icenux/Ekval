package io.github.icenux.ekval.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.icenux.ekval.app
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Brings the effect back after the phone restarts or the app is updated, if it was on and the
 * user wants it back after a restart. An update stops the service like a restart does.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        val app = context.app
        app.scope.launch {
            try {
                val settings = app.settings.settings.first()
                if (settings.enabled && settings.startOnBoot && !app.serviceRunning.value) {
                    EqService.startOrSwitchOff(app)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
