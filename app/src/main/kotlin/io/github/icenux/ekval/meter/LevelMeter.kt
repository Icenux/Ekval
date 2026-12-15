package io.github.icenux.ekval.meter

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect

/** The meter reads the output mix through the Visualizer, which needs the microphone permission. */
fun Context.canMeterLevels(): Boolean =
    checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

/**
 * The level of each of [frequencies] in what the device plays, while the screen is in front and
 * [enabled]. The Visualizer hears the mixed output, so both channels read the same. Null when off,
 * not allowed, or when the device has no Visualizer for the output mix; [onFailure] says why.
 */
@Composable
fun rememberBandLevels(enabled: Boolean, frequencies: List<Double>, onFailure: (String) -> Unit): State<BandLevels?> {
    val context = LocalContext.current
    val levels = remember { mutableStateOf<BandLevels?>(null) }
    LifecycleResumeEffect(enabled, frequencies) {
        val visualizer = if (enabled && context.canMeterLevels()) open(frequencies, levels, onFailure) else null
        onPauseOrDispose {
            visualizer?.runCatching {
                setEnabled(false)
                release()
            }
            levels.value = null
        }
    }
    return levels
}

// The Visualizer reports every failure, from a missing engine to a refused session, as RuntimeException.
@Suppress("TooGenericExceptionCaught")
private fun open(
    frequencies: List<Double>,
    levels: MutableState<BandLevels?>,
    onFailure: (String) -> Unit
): Visualizer? {
    // Unsupported, busy or refused: the meter stays hidden rather than the screen failing.
    val visualizer = try {
        Visualizer(OUTPUT_MIX)
    } catch (e: RuntimeException) {
        onFailure("level meter unavailable: ${e.javaClass.simpleName}")
        return null
    }
    val ballistics = Ballistics()
    return try {
        visualizer.apply {
            enabled = false
            captureSize = Visualizer.getCaptureSizeRange()[1]
            scalingMode = Visualizer.SCALING_MODE_AS_PLAYED
            // The callbacks arrive on the main thread, which created the Visualizer.
            setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(v: Visualizer, waveform: ByteArray, samplingRate: Int) = Unit

                    override fun onFftDataCapture(v: Visualizer, fft: ByteArray, samplingRate: Int) {
                        val db = bandLevelsDb(fft, samplingRate / MILLI, frequencies)
                        levels.value = ballistics.update(db, SystemClock.elapsedRealtime())
                    }
                },
                Visualizer.getMaxCaptureRate(),
                false,
                true
            )
            enabled = true
        }
    } catch (e: RuntimeException) {
        visualizer.release()
        onFailure("level meter unavailable: ${e.javaClass.simpleName}")
        null
    }
}

/** Session 0: the mix of everything the device plays. */
private const val OUTPUT_MIX = 0

/** The Visualizer gives sampling rates in millihertz. */
private const val MILLI = 1000.0
