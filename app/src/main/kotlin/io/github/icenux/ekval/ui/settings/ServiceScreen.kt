package io.github.icenux.ekval.ui.settings

import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.PowerManager
import android.provider.Settings as SystemSettings
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.service.EqService
import io.github.icenux.ekval.service.EqTileService
import io.github.icenux.ekval.service.labelRes
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.InfoCard
import io.github.icenux.ekval.ui.components.LinkRow
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.components.SubPage
import io.github.icenux.ekval.ui.components.SwitchRow
import io.github.icenux.ekval.ui.eq.outputTitle
import java.util.Date

@Composable
fun ServiceScreen(viewModel: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val startedAt by viewModel.serviceStartedAt.collectAsStateWithLifecycle()
    val output by viewModel.output.collectAsStateWithLifecycle()
    val current = settings ?: Settings()
    // The exemption is granted in a system dialog, so look again whenever the page comes back.
    var unrestricted by remember { mutableStateOf(context.isUnrestricted()) }
    LifecycleResumeEffect(Unit) {
        unrestricted = context.isUnrestricted()
        onPauseOrDispose {}
    }

    SubPage(title = stringResource(R.string.service_page_title), onBack = onBack) { modifier ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val since = startedAt
            if (since != null) {
                InfoCard(
                    title = stringResource(R.string.service_running),
                    text = stringResource(
                        R.string.service_running_since,
                        DateFormat.getTimeFormat(context).format(Date(since)),
                        outputTitle(output)
                    ),
                    icon = R.drawable.ic_check
                )
            } else {
                InfoCard(
                    title = stringResource(R.string.service_stopped),
                    text = stringResource(R.string.service_stopped_text),
                    icon = R.drawable.ic_power_settings_new
                )
            }
            SectionCard {
                SwitchRow(
                    title = stringResource(R.string.service_start_on_boot),
                    subtitle = stringResource(R.string.service_start_on_boot_subtitle),
                    checked = current.startOnBoot,
                    onCheckedChange = { on -> viewModel.updateSettings { it.copy(startOnBoot = on) } },
                    icon = R.drawable.ic_power_settings_new
                )
                LinkRow(
                    title = stringResource(R.string.service_tile),
                    subtitle = stringResource(R.string.service_tile_subtitle),
                    icon = R.drawable.ic_tune,
                    onClick = { context.requestTile() }
                )
                LinkRow(
                    title = stringResource(R.string.service_notification),
                    subtitle = stringResource(R.string.service_notification_subtitle),
                    icon = R.drawable.ic_notifications,
                    onClick = { context.openChannelSettings() }
                )
                LinkRow(
                    title = stringResource(R.string.service_battery),
                    subtitle = stringResource(
                        if (unrestricted) R.string.service_battery_granted else R.string.service_battery_subtitle
                    ),
                    icon = R.drawable.ic_battery_full,
                    onClick = { context.openBatterySettings(unrestricted) }
                )
            }
            InfoCard(
                title = stringResource(R.string.service_why_notification),
                text = stringResource(R.string.service_why_notification_text)
            )
        }
    }
}

/** Offers to add the quick settings tile; the system shows its own dialog and ignores repeats. */
private fun Context.requestTile() {
    getSystemService(StatusBarManager::class.java).requestAddTileService(
        EqTileService.component(this),
        getString(R.string.tile_label),
        Icon.createWithResource(this, R.drawable.ic_notification),
        mainExecutor
    ) { }
}

internal fun Context.isUnrestricted(): Boolean =
    getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

/**
 * Opens [intent], else [fallback]; false when neither can be opened. Some devices lack a system
 * page or a browser, and that must never crash the app.
 */
internal fun Context.startSafely(intent: Intent, fallback: Intent? = null): Boolean =
    listOfNotNull(intent, fallback).any { candidate ->
        try {
            startActivity(candidate)
            true
        } catch (ignored: ActivityNotFoundException) {
            false
        } catch (ignored: SecurityException) {
            false
        }
    }

/** The service notification cannot be switched off by the app; the system page of its channel can hide it. */
private fun Context.openChannelSettings() {
    EqService.createChannel(this)
    startSafely(
        Intent(SystemSettings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(SystemSettings.EXTRA_APP_PACKAGE, packageName)
            .putExtra(SystemSettings.EXTRA_CHANNEL_ID, EqService.CHANNEL_ID),
        fallback = Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(SystemSettings.EXTRA_APP_PACKAGE, packageName)
    )
}

/**
 * Asks for the exemption from battery optimisation. The app keeps an audio effect on for other
 * apps' playback, which the system would otherwise stop; once granted, the list page lets the
 * user take it back.
 */
@SuppressLint("BatteryLife")
internal fun Context.openBatterySettings(unrestricted: Boolean) {
    val list = Intent(SystemSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    if (unrestricted) {
        startSafely(list)
    } else {
        startSafely(
            Intent(SystemSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, "package:$packageName".toUri()),
            fallback = list
        )
    }
}
