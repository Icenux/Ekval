package io.github.icenux.ekval.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every theme must stay readable: text and accents at 4.5:1, outlines at 3:1. */
class PaletteContrastTest {
    private fun Palette.surfaces() = listOf(
        "background" to background,
        "surface" to surface,
        "surfaceHigh" to surfaceHigh
    )

    @Suppress("LongParameterList")
    private fun check(theme: String, what: String, foreground: Int, on: String, background: Int, minimum: Double) {
        val ratio = contrastRatio(foreground, background)
        assertTrue("$theme: $what on $on has contrast %.2f, needs $minimum".format(ratio), ratio >= minimum)
    }

    @Test
    fun contrastRatioMatchesKnownValues() {
        assertEquals(21.0, contrastRatio(0x000000, 0xFFFFFF), 1e-9)
        assertEquals(1.0, contrastRatio(0x123456, 0x123456), 1e-9)
        assertEquals(contrastRatio(0x00695C, 0xF6FAF9), contrastRatio(0xF6FAF9, 0x00695C), 0.0)
    }

    @Test
    fun textAndAccentsAreReadableOnEverySurface() {
        for ((theme, palette) in Palettes.all) {
            for ((surfaceName, surface) in palette.surfaces()) {
                check(theme, "onSurface", palette.onSurface, surfaceName, surface, TEXT)
                check(theme, "onSurfaceVariant", palette.onSurfaceVariant, surfaceName, surface, TEXT)
                check(theme, "primary", palette.primary, surfaceName, surface, TEXT)
                check(theme, "secondary", palette.secondary, surfaceName, surface, TEXT)
                check(theme, "error", palette.error, surfaceName, surface, TEXT)
                check(theme, "outline", palette.outline, surfaceName, surface, OUTLINE)
            }
        }
    }

    @Test
    fun textOnFilledColoursIsReadable() {
        for ((theme, palette) in Palettes.all) {
            check(theme, "onPrimary", palette.onPrimary, "primary", palette.primary, TEXT)
            check(theme, "onSecondary", palette.onSecondary, "secondary", palette.secondary, TEXT)
            check(theme, "onError", palette.onError, "error", palette.error, TEXT)
            check(
                theme,
                "onPrimaryContainer",
                palette.onPrimaryContainer,
                "primaryContainer",
                palette.primaryContainer,
                TEXT
            )
            check(
                theme,
                "onSecondaryContainer",
                palette.onSecondaryContainer,
                "secondaryContainer",
                palette.secondaryContainer,
                TEXT
            )
            check(theme, "onErrorContainer", palette.onErrorContainer, "errorContainer", palette.errorContainer, TEXT)
            check(theme, "onSurface", palette.onSurface, "primaryContainer", palette.primaryContainer, TEXT)
            check(theme, "onSurface", palette.onSurface, "secondaryContainer", palette.secondaryContainer, TEXT)
        }
    }

    @Test
    fun amoledBackgroundIsPureBlack() {
        assertEquals(0x000000, Palettes.Amoled.background)
    }

    private companion object {
        const val TEXT = 4.5
        const val OUTLINE = 3.0
    }
}
