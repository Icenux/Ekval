package io.github.icenux.ekval.ui.theme

/**
 * The colours of one theme as 0xRRGGBB values. Every theme is a complete look; nothing is
 * derived from another theme. Post-EQ uses [primary], pre-EQ (headphone correction) [secondary].
 */
data class Palette(
    val dark: Boolean,
    val background: Int,
    val surface: Int,
    val surfaceHigh: Int,
    val onSurface: Int,
    val onSurfaceVariant: Int,
    val outline: Int,
    val outlineVariant: Int,
    val primary: Int,
    val onPrimary: Int,
    val primaryContainer: Int,
    val onPrimaryContainer: Int,
    val secondary: Int,
    val onSecondary: Int,
    val secondaryContainer: Int,
    val onSecondaryContainer: Int,
    val error: Int,
    val onError: Int,
    val errorContainer: Int,
    val onErrorContainer: Int
)

object Palettes {
    val Light = Palette(
        dark = false,
        background = 0xF6FAF9,
        surface = 0xE9F0EF,
        surfaceHigh = 0xDDE6E4,
        onSurface = 0x161D1C,
        onSurfaceVariant = 0x3F4947,
        outline = 0x6F7977,
        outlineVariant = 0xBFC9C6,
        primary = 0x00695C,
        onPrimary = 0xFFFFFF,
        primaryContainer = 0xB7F0E3,
        onPrimaryContainer = 0x00201B,
        secondary = 0x8A5100,
        onSecondary = 0xFFFFFF,
        secondaryContainer = 0xFFDDB5,
        onSecondaryContainer = 0x2B1700,
        error = 0xBA1A1A,
        onError = 0xFFFFFF,
        errorContainer = 0xFFDAD6,
        onErrorContainer = 0x410002
    )

    val Amoled = Palette(
        dark = true,
        background = 0x000000,
        surface = 0x0B120B,
        surfaceHigh = 0x161F16,
        onSurface = 0xE0E6E0,
        onSurfaceVariant = 0xBFC9BF,
        outline = 0x8A948A,
        outlineVariant = 0x263026,
        primary = 0x00AA00,
        onPrimary = 0x00240A,
        primaryContainer = 0x064D0A,
        onPrimaryContainer = 0xB8F5B8,
        secondary = 0xB8F5B8,
        onSecondary = 0x00240A,
        secondaryContainer = 0x123A14,
        onSecondaryContainer = 0xCFF7CF,
        error = 0xFFB4AB,
        onError = 0x690005,
        errorContainer = 0x5C1410,
        onErrorContainer = 0xFFDAD6
    )

    val Sahara = Palette(
        dark = false,
        background = 0xE9D2A4,
        surface = 0xDCBF88,
        surfaceHigh = 0xCDAD70,
        onSurface = 0x2A1C08,
        onSurfaceVariant = 0x4A3414,
        outline = 0x71582A,
        outlineVariant = 0xBFA26A,
        primary = 0x732E0A,
        onPrimary = 0xFFFFFF,
        primaryContainer = 0xF0B98A,
        onPrimaryContainer = 0x33130A,
        secondary = 0x1A4859,
        onSecondary = 0xFFFFFF,
        secondaryContainer = 0xBBD9E3,
        onSecondaryContainer = 0x08262F,
        error = 0x861608,
        onError = 0xFFFFFF,
        errorContainer = 0xF4C3B5,
        onErrorContainer = 0x3B0A04
    )

    val Aqua = Palette(
        dark = true,
        background = 0x06222D,
        surface = 0x0C3443,
        surfaceHigh = 0x134759,
        onSurface = 0xE3F6FB,
        onSurfaceVariant = 0xA9D3E0,
        outline = 0x6FA2B5,
        outlineVariant = 0x245A70,
        primary = 0x4FD8F0,
        onPrimary = 0x00323D,
        primaryContainer = 0x0E5A6E,
        onPrimaryContainer = 0xC3F1FB,
        secondary = 0xFF9E80,
        onSecondary = 0x4A1A0C,
        secondaryContainer = 0x5A2C1E,
        onSecondaryContainer = 0xFFDBCF,
        error = 0xFFB4AB,
        onError = 0x690005,
        errorContainer = 0x7A2A22,
        onErrorContainer = 0xFFDAD6
    )

    val all: Map<String, Palette> = mapOf("Light" to Light, "AMOLED" to Amoled, "Sahara" to Sahara, "Aqua" to Aqua)
}

private const val CHANNEL_MAX = 255.0
private const val LINEAR_THRESHOLD = 0.03928
private const val LINEAR_DIVISOR = 12.92
private const val GAMMA_OFFSET = 0.055
private const val GAMMA_DIVISOR = 1.055
private const val GAMMA = 2.4
private const val RED_WEIGHT = 0.2126
private const val GREEN_WEIGHT = 0.7152
private const val BLUE_WEIGHT = 0.0722
private const val FLARE = 0.05
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val CHANNEL_MASK = 0xFF

private fun relativeLuminance(rgb: Int): Double {
    fun channel(value: Int): Double {
        val c = value / CHANNEL_MAX
        return if (c <= LINEAR_THRESHOLD) c / LINEAR_DIVISOR else Math.pow((c + GAMMA_OFFSET) / GAMMA_DIVISOR, GAMMA)
    }
    return RED_WEIGHT * channel(rgb shr RED_SHIFT and CHANNEL_MASK) +
        GREEN_WEIGHT * channel(rgb shr GREEN_SHIFT and CHANNEL_MASK) +
        BLUE_WEIGHT * channel(rgb and CHANNEL_MASK)
}

/** WCAG contrast ratio of two 0xRRGGBB colours, from 1 (none) to 21. */
fun contrastRatio(first: Int, second: Int): Double {
    val a = relativeLuminance(first)
    val b = relativeLuminance(second)
    return (maxOf(a, b) + FLARE) / (minOf(a, b) + FLARE)
}
