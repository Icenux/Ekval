package io.github.icenux.ekval

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.icenux.ekval.data.model.ThemeChoice
import io.github.icenux.ekval.service.EqService
import io.github.icenux.ekval.ui.EkvalNavigation
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.theme.EkvalTheme
import io.github.icenux.ekval.ui.theme.isDarkTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val application = app
        setContent {
            val viewModel: MainViewModel = viewModel { MainViewModel(application) }
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val theme = settings?.theme ?: ThemeChoice.SYSTEM
            val dark = isDarkTheme(theme)
            // The system bars follow the app's theme, not the phone's.
            LaunchedEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            EkvalTheme(theme) {
                if (settings != null) {
                    EkvalNavigation(viewModel)
                } else {
                    // The settings file is read in a moment; show the theme's background meanwhile.
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
                }
            }
        }
    }

    /**
     * The service only starts on its own after boot, so bring it back when the app is opened.
     * While the app is visible it follows the output itself, so the header is right with the
     * effect off too.
     */
    override fun onStart() {
        super.onStart()
        app.outputs.start()
        lifecycleScope.launch {
            if (app.settings.settings.first().enabled && !app.serviceRunning.value) EqService.startOrSwitchOff(app)
        }
    }

    override fun onStop() {
        app.outputs.stop()
        super.onStop()
    }
}
