package io.github.icenux.ekval.ui.eq

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The widths around the bands on the EQ page. A phone held upright has little room, so it takes
 * narrower margins, a scale in whole decibels ("+12 dB") and narrower columns for up to
 * [FITTED_BANDS] bands; more bands scroll sideways. A tablet keeps the wider measures.
 */
internal class EqMetrics(
    /** Left and right of the page, the header with the main switch included. */
    val pageMargin: Dp,
    /** Inside the card, before the scale. */
    val cardStart: Dp,
    /** Inside the card, after the bands. */
    val cardEnd: Dp,
    /** The dB scale beside the bands, with [scaleStart] before and [scaleEnd] after its labels. */
    val scaleWidth: Dp,
    val scaleStart: Dp,
    val scaleEnd: Dp,
    /** The scale leaves out the decimal, see [scaleLabel]. */
    val wholeDb: Boolean,
    private val fittedMinimum: Dp,
    private val scrollingMinimum: Dp
) {
    /** The narrowest a column of [count] bands gets before the bands scroll instead. */
    fun minColumn(count: Int): Dp = if (count <= FITTED_BANDS) fittedMinimum else scrollingMinimum

    /** What is left for the bands of a page [pageWidth] wide. */
    fun bandArea(pageWidth: Dp): Dp = pageWidth - pageMargin * 2 - cardStart - cardEnd - scaleWidth

    companion object {
        /** Up to this many bands share the width of a phone without scrolling. */
        const val FITTED_BANDS = 10

        private val phone = EqMetrics(
            pageMargin = 12.dp,
            cardStart = 8.dp,
            cardEnd = 4.dp,
            scaleWidth = 42.dp,
            scaleStart = 0.dp,
            scaleEnd = 4.dp,
            wholeDb = true,
            fittedMinimum = 26.dp,
            scrollingMinimum = 30.dp
        )
        private val tablet = EqMetrics(
            pageMargin = 16.dp,
            cardStart = 16.dp,
            cardEnd = 8.dp,
            scaleWidth = 52.dp,
            scaleStart = 8.dp,
            scaleEnd = 4.dp,
            wholeDb = false,
            fittedMinimum = 30.dp,
            scrollingMinimum = 30.dp
        )

        /** The measures for a page [pageWidth] wide: a phone's below [COMPACT_WIDTH]. */
        fun of(pageWidth: Dp): EqMetrics = if (pageWidth < COMPACT_WIDTH) phone else tablet
    }
}

/** How wide each band column is and whether the bands scroll sideways. */
internal data class BandColumns(val width: Dp, val scrolls: Boolean)

/** [count] columns sharing [available]: as wide as fits, but never narrower than [minimum]. */
internal fun bandColumns(available: Dp, count: Int, minimum: Dp): BandColumns {
    val fitted = available / count
    return if (fitted < minimum) BandColumns(minimum, scrolls = true) else BandColumns(fitted, scrolls = false)
}

/** The band columns on a page [pageWidth] wide with [count] bands, from the measures of [EqMetrics]. */
internal fun bandColumnsOnPage(pageWidth: Dp, count: Int): BandColumns {
    val metrics = EqMetrics.of(pageWidth)
    return bandColumns(metrics.bandArea(pageWidth), count, metrics.minColumn(count))
}

/** Below this width, a phone held upright, the page takes the narrow measures and the header two rows. */
internal val COMPACT_WIDTH = 600.dp
