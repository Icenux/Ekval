package io.github.icenux.ekval.data.catalog

import io.github.icenux.ekval.data.model.CorrectionSource
import io.github.icenux.ekval.data.model.EqNode
import io.github.icenux.ekval.data.model.FilterType
import io.github.icenux.ekval.data.model.ParametricFilter
import java.io.InputStream
import java.text.Normalizer
import java.util.Locale
import java.util.zip.GZIPInputStream
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** How a headphone is worn, as AutoEq groups its results. */
enum class HeadphoneKind(val code: String) {
    OVER_EAR("o"),
    IN_EAR("i"),
    EARBUD("e")
}

/**
 * One headphone of the catalog: the measurement AutoEq recommends for it, in both formats.
 * The GraphicEQ gains are kept in tenths of a decibel and turned into points only when needed.
 */
class CatalogEntry(
    val name: String,
    val source: String,
    val rig: String,
    val kind: HeadphoneKind,
    private val filters: List<ParametricFilter>,
    private val tenths: IntArray,
    private val frequencies: DoubleArray
) {
    internal val searchKey: String = normalize("$name $source")

    val parametric: CorrectionSource.Parametric get() = CorrectionSource.Parametric(filters)

    val graphic: CorrectionSource.Graphic
        get() = CorrectionSource.Graphic(List(tenths.size) { EqNode(frequencies[it], tenths[it] / TENTHS) })

    /** "oratory1990" or "crinacle · 711". */
    val measuredBy: String get() = if (rig.isEmpty()) source else "$source · $rig"

    private companion object {
        const val TENTHS = 10.0
    }
}

/** The offline catalog built by tools/catalog/build_catalog.py from a pinned AutoEq commit. */
class Catalog(val autoEqCommit: String, val entries: List<CatalogEntry>) {
    /** Entries whose name or source contains every word of [query], optionally of one [kind]. */
    fun search(query: String, kind: HeadphoneKind? = null): List<CatalogEntry> {
        val words = normalize(query).split(' ').filter { it.isNotEmpty() }
        return entries.filter { entry ->
            (kind == null || entry.kind == kind) && words.all { it in entry.searchKey }
        }
    }

    companion object {
        const val ASSET = "catalog/autoeq.catalog"
        private const val FORMAT = 1
        private val json = Json { ignoreUnknownKeys = true }

        /** Reads the gzip-compressed catalog. */
        fun read(input: InputStream): Catalog = parse(GZIPInputStream(input).use { it.readBytes().decodeToString() })

        /** Reads the catalog JSON. @throws SerializationException when it is not a catalog this app understands. */
        fun parse(text: String): Catalog = try {
            val root = json.parseToJsonElement(text).jsonObject
            val format = root.getValue("format").jsonPrimitive.int
            if (format != FORMAT) throw SerializationException("catalog format $format is not supported")
            val frequencies = root.getValue("frequencies").jsonArray.map { it.jsonPrimitive.double }.toDoubleArray()
            val entries = root.getValue("items").jsonArray.map { entry(it.jsonObject, frequencies) }
            Catalog(root.getValue("autoeq").jsonPrimitive.content, entries)
        } catch (e: IllegalArgumentException) {
            throw SerializationException("not a valid catalog", e)
        } catch (e: NoSuchElementException) {
            throw SerializationException("catalog is missing a field", e)
        }

        private fun entry(item: JsonObject, frequencies: DoubleArray): CatalogEntry {
            val code = item.getValue("c").jsonPrimitive.content
            return CatalogEntry(
                name = item.getValue("n").jsonPrimitive.content,
                source = item.getValue("s").jsonPrimitive.content,
                rig = item.getValue("r").jsonPrimitive.content,
                kind = HeadphoneKind.entries.first { it.code == code },
                filters = item.getValue("p").jsonArray.map { filter(it.jsonArray) },
                tenths = item.getValue("g").jsonArray.map { it.jsonPrimitive.int }.toIntArray(),
                frequencies = frequencies
            )
        }

        private fun filter(values: JsonArray): ParametricFilter {
            val type = when (values[0].jsonPrimitive.content) {
                "LSC" -> FilterType.LOW_SHELF
                "HSC" -> FilterType.HIGH_SHELF
                else -> FilterType.PEAKING
            }
            return ParametricFilter(
                type,
                values[1].jsonPrimitive.double,
                values[2].jsonPrimitive.double,
                values[3].jsonPrimitive.double
            )
        }
    }
}

/** Lower case without accents, so "ecoute" finds "écoute". */
internal fun normalize(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
