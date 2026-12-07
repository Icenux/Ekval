package io.github.icenux.ekval

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.icenux.ekval.audio.engine.BackendState
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.service.EqService
import io.github.icenux.ekval.service.labelRes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                val settings by app.settings.settings.collectAsStateWithLifecycle(Settings())
                val output by app.outputs.output.collectAsStateWithLifecycle()
                val backend by app.backend.state.collectAsStateWithLifecycle()
                val scope = rememberCoroutineScope()
                val turnOn: () -> Unit = {
                    scope.launch {
                        app.settings.update { it.copy(enabled = true) }
                        EqService.start(this@MainActivity)
                    }
                }
                // The service must show a notification; ask once, but turn on either way.
                val askNotifications = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { turnOn() }
                Scaffold { padding ->
                    Column(
                        modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.main_switch), style = MaterialTheme.typography.titleLarge)
                                Text(stringResource(output.labelRes), style = MaterialTheme.typography.bodyMedium)
                            }
                            Switch(
                                checked = settings.enabled,
                                onCheckedChange = { on ->
                                    when {
                                        !on -> scope.launch { app.settings.update { it.copy(enabled = false) } }
                                        hasNotificationPermission() -> turnOn()
                                        else -> askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                            )
                        }
                        Text(statusText(settings.enabled, backend))
                    }
                }
            }
        }
    }

    /** The service only starts on its own after boot, so bring it back when the app is opened. */
    override fun onStart() {
        super.onStart()
        lifecycleScope.launch {
            if (app.settings.settings.first().enabled && !app.serviceRunning.value) EqService.start(this@MainActivity)
        }
    }

    private fun hasNotificationPermission(): Boolean =
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
}

@androidx.compose.runtime.Composable
private fun statusText(enabled: Boolean, backend: BackendState): String = when {
    !enabled -> stringResource(R.string.engine_off)
    backend.hasFailure -> stringResource(R.string.engine_failed)
    backend.attachedCount == 0 -> stringResource(R.string.engine_waiting)
    else -> pluralStringResource(R.plurals.engine_sessions, backend.attachedCount, backend.attachedCount)
}
