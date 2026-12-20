package io.github.icenux.ekval.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import io.github.icenux.ekval.app

/**
 * Forgets the playback sessions of an app that is removed, updated, force-stopped or cleared:
 * its sessions ended with its processes. Android tells only about apps this app can see, so
 * a player it cannot see keeps its sessions until newer ones push them out.
 */
class PackageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val packageName = intent.data?.schemeSpecificPart ?: return
        context.app.sessions.packageGone(packageName)
    }

    companion object {
        fun filter() = IntentFilter().apply {
            // Also sent before an update, which ends the app's processes too.
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_RESTARTED)
            addAction(Intent.ACTION_PACKAGE_DATA_CLEARED)
            addDataScheme("package")
        }
    }
}
