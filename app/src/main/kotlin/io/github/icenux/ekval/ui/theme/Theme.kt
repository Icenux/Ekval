package io.github.icenux.ekval.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import io.github.icenux.ekval.R
import io.github.icenux.ekval.data.model.ThemeChoice

private const val OPAQUE = 0xFF000000

private fun color(rgb: Int) = Color(OPAQUE or rgb.toLong())

fun paletteFor(choice: ThemeChoice, systemDark: Boolean): Palette = when (choice) {
    ThemeChoice.SYSTEM -> if (systemDark) Palettes.Amoled else Palettes.Light
    ThemeChoice.LIGHT -> Palettes.Light
    ThemeChoice.AMOLED -> Palettes.Amoled
    ThemeChoice.SAHARA -> Palettes.Sahara
    ThemeChoice.AQUA -> Palettes.Aqua
}

private fun Palette.toColorScheme(): ColorScheme {
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = color(primary),
        onPrimary = color(onPrimary),
        primaryContainer = color(primaryContainer),
        onPrimaryContainer = color(onPrimaryContainer),
        inversePrimary = color(primaryContainer),
        // Material components use the secondary roles for generic accents (navigation indicator,
        // segmented and tonal buttons). In Ekval those belong to the accent; the secondary
        // palette colour is reserved for the pre-EQ and reaches it through LocalPreEqColors.
        secondary = color(primary),
        onSecondary = color(onPrimary),
        secondaryContainer = color(primaryContainer),
        onSecondaryContainer = color(onPrimaryContainer),
        tertiary = color(primary),
        onTertiary = color(onPrimary),
        tertiaryContainer = color(primaryContainer),
        onTertiaryContainer = color(onPrimaryContainer),
        background = color(background),
        onBackground = color(onSurface),
        surface = color(background),
        onSurface = color(onSurface),
        surfaceVariant = color(surfaceHigh),
        onSurfaceVariant = color(onSurfaceVariant),
        surfaceTint = color(primary),
        inverseSurface = color(onSurface),
        inverseOnSurface = color(background),
        error = color(error),
        onError = color(onError),
        errorContainer = color(errorContainer),
        onErrorContainer = color(onErrorContainer),
        outline = color(outline),
        outlineVariant = color(outlineVariant),
        scrim = Color.Black,
        surfaceBright = color(surfaceHigh),
        surfaceDim = color(background),
        surfaceContainerLowest = color(background),
        surfaceContainerLow = color(surface),
        surfaceContainer = color(surface),
        surfaceContainerHigh = color(surfaceHigh),
        surfaceContainerHighest = color(surfaceHigh)
    )
}

private fun roboto(weight: FontWeight) = Font(
    resId = R.font.roboto,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

/** Roboto is bundled so that the app looks the same on phones whose makers replace the system font. */
private val Roboto = FontFamily(
    roboto(FontWeight.Normal),
    roboto(FontWeight.Medium),
    roboto(FontWeight.SemiBold),
    roboto(FontWeight.Bold)
)

private fun Typography.withFamily(family: FontFamily): Typography {
    fun TextStyle.inFamily() = copy(fontFamily = family)
    return copy(
        displayLarge = displayLarge.inFamily(),
        displayMedium = displayMedium.inFamily(),
        displaySmall = displaySmall.inFamily(),
        headlineLarge = headlineLarge.inFamily(),
        headlineMedium = headlineMedium.inFamily(),
        headlineSmall = headlineSmall.inFamily(),
        titleLarge = titleLarge.inFamily(),
        titleMedium = titleMedium.inFamily(),
        titleSmall = titleSmall.inFamily(),
        bodyLarge = bodyLarge.inFamily(),
        bodyMedium = bodyMedium.inFamily(),
        bodySmall = bodySmall.inFamily(),
        labelLarge = labelLarge.inFamily(),
        labelMedium = labelMedium.inFamily(),
        labelSmall = labelSmall.inFamily()
    )
}

/** The colours of the pre-EQ (headphone correction), kept apart from the Material roles. */
data class PreEqColors(val color: Color, val container: Color, val onContainer: Color)

val LocalPreEqColors = staticCompositionLocalOf {
    PreEqColors(Color.Unspecified, Color.Unspecified, Color.Unspecified)
}

@Composable
fun EkvalTheme(choice: ThemeChoice, content: @Composable () -> Unit) {
    val palette = paletteFor(choice, isSystemInDarkTheme())
    val preEq = PreEqColors(
        color = color(palette.secondary),
        container = color(palette.secondaryContainer),
        onContainer = color(palette.onSecondaryContainer)
    )
    CompositionLocalProvider(LocalPreEqColors provides preEq) {
        MaterialTheme(
            colorScheme = palette.toColorScheme(),
            typography = Typography().withFamily(Roboto),
            content = content
        )
    }
}

/** True when the current theme is one of the dark ones; the system bars follow it. */
@Composable
fun isDarkTheme(choice: ThemeChoice): Boolean = paletteFor(choice, isSystemInDarkTheme()).dark
