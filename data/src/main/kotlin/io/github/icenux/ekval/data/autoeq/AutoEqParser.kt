package io.github.icenux.ekval.data.autoeq

import io.github.icenux.ekval.data.model.CorrectionSource
import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.FilterType
import io.github.icenux.ekval.data.model.ParametricFilter

/** Why a file could not be read as an AutoEq correction. */
enum class ImportError {
    /** The file is empty or too large to be a correction file. */
    EMPTY_OR_TOO_LARGE,

    /** Neither a GraphicEQ line nor ParametricEQ filters were found. */
    UNKNOWN_FORMAT,

    /** The format was recognised, but a value is missing or out of range. */
    BAD_VALUE
}

class ImportException(val error: ImportError, message: String) : Exception(message)

/**
 * Reads the two text formats AutoEq produces. The format is recognised from the content, not
 * from the file name. The ParametricEQ preamp is ignored: the attenuator takes care of headroom.
 */
object AutoEqParser {
    /** Larger files are not correction files; the limit keeps a wrong pick from filling memory. */
    const val MAX_CHARS = 256 * 1024

    private const val MIN_HZ = 10.0
    private const val MAX_HZ = 24_000.0
    private const val MAX_GAIN_DB = 30.0
    private const val MIN_Q = 0.01
    private const val MAX_Q = 100.0
    private const val DEFAULT_SHELF_Q = 0.71
    private const val MIN_GRAPHIC_POINTS = 2
    private val BYTE_ORDER_MARK = Char(0xFEFF)

    private val graphicLine = Regex("""^\s*GraphicEQ\s*:(.*)$""", RegexOption.IGNORE_CASE)
    private val filterLine = Regex("""^\s*Filter\s*\d*\s*:\s*(ON|OFF)\s+([A-Z]+)\s+(.*)$""", RegexOption.IGNORE_CASE)
    private val fc = Regex("""Fc\s+(\S+)\s*Hz""", RegexOption.IGNORE_CASE)
    private val gain = Regex("""Gain\s+(\S+)\s*dB""", RegexOption.IGNORE_CASE)
    private val q = Regex("""Q\s+(\S+)""")

    fun parse(text: String): CorrectionSource {
        if (text.isBlank() || text.length > MAX_CHARS) {
            throw ImportException(ImportError.EMPTY_OR_TOO_LARGE, "empty or too large")
        }
        val lines = text.lineSequence().map { it.trimStart(BYTE_ORDER_MARK) }.toList()
        lines.firstNotNullOfOrNull { graphicLine.find(it) }?.let { return graphic(it.groupValues[1]) }
        val filters = lines.mapNotNull { filterLine.find(it) }
        if (filters.isEmpty()) throw ImportException(ImportError.UNKNOWN_FORMAT, "no GraphicEQ line and no filters")
        val active = filters.mapNotNull(::filter)
        if (active.isEmpty()) bad("file with every filter turned off")
        return CorrectionSource.Parametric(active)
    }

    /** A readable name from the file name AutoEq uses, for example "Model ParametricEQ.txt" → "Model". */
    fun nameFromFile(fileName: String): String = fileName
        .substringBeforeLast('.')
        .replace(Regex("""\s*(ParametricEQ|GraphicEQ|FixedBandEQ)$""", RegexOption.IGNORE_CASE), "")
        .trim()

    private fun graphic(values: String): CorrectionSource.Graphic {
        val points = values.split(';').filter { it.isNotBlank() }.map { pair ->
            val parts = pair.trim().split(Regex("""\s+"""))
            if (parts.size != 2) bad("point \"$pair\"")
            EqNode(frequency(parts[0]), gainDb(parts[1]))
        }
        if (points.size < MIN_GRAPHIC_POINTS) bad("too few points")
        return CorrectionSource.Graphic(points.sortedBy { it.frequencyHz })
    }

    private fun filter(match: MatchResult): ParametricFilter? {
        if (match.groupValues[1].equals("OFF", ignoreCase = true)) return null
        val type = when (match.groupValues[2].uppercase()) {
            "PK", "PEQ" -> FilterType.PEAKING
            "LS", "LSC" -> FilterType.LOW_SHELF
            "HS", "HSC" -> FilterType.HIGH_SHELF
            else -> bad("filter type ${match.groupValues[2]}")
        }
        val rest = match.groupValues[3]
        val frequency = fc.find(rest)?.groupValues?.get(1)?.let(::frequency) ?: bad("filter without Fc")
        val gainDb = gain.find(rest)?.groupValues?.get(1)?.let(::gainDb) ?: bad("filter without gain")
        val quality = q.find(rest)?.groupValues?.get(1)?.let(::quality)
            ?: if (type == FilterType.PEAKING) bad("peaking filter without Q") else DEFAULT_SHELF_Q
        return ParametricFilter(type, frequency, gainDb, quality)
    }

    private fun number(text: String): Double =
        text.toDoubleOrNull()?.takeIf { it.isFinite() } ?: bad("number \"$text\"")

    private fun frequency(text: String) = number(text).also { if (it !in MIN_HZ..MAX_HZ) bad("frequency $it") }

    private fun gainDb(text: String) = number(text).also { if (it !in -MAX_GAIN_DB..MAX_GAIN_DB) bad("gain $it") }

    private fun quality(text: String) = number(text).also { if (it !in MIN_Q..MAX_Q) bad("Q $it") }

    private fun bad(what: String): Nothing = throw ImportException(ImportError.BAD_VALUE, "bad $what")
}
