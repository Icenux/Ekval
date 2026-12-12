package io.github.icenux.ekval.ui

import java.util.Locale
import kotlin.math.abs

private const val KILO = 1000.0
private const val SMALL_MS = 10.0
private const val TENTHS = 10.0
private const val MINUS = '−'

/** Shows a frequency the way the EQ labels it: "120 Hz", "2.4 kHz". */
fun formatFrequency(hz: Double, locale: Locale): String =
    if (hz >= KILO) String.format(locale, "%.1f kHz", hz / KILO) else String.format(locale, "%.0f Hz", hz)

/** Shows a gain with one decimal and a sign for anything but zero: "+3.5 dB", "−4.2 dB", "0.0 dB". */
fun formatDb(db: Double, locale: Locale, signed: Boolean = true): String {
    val rounded = Math.round(db * TENTHS) / TENTHS
    val pattern = if (signed && rounded != 0.0) "%+.1f dB" else "%.1f dB"
    return typographicMinus(String.format(locale, pattern, if (rounded == 0.0) 0.0 else rounded))
}

/** Shows a time constant: one decimal below 10 ms, whole milliseconds above. */
fun formatMs(ms: Double, locale: Locale): String =
    if (abs(ms) < SMALL_MS) String.format(locale, "%.1f ms", ms) else String.format(locale, "%.0f ms", ms)

private fun typographicMinus(text: String): String = text.replace('-', MINUS)
