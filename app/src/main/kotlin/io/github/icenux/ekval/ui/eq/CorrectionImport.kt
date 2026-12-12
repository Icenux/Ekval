package io.github.icenux.ekval.ui.eq

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import io.github.icenux.ekval.data.autoeq.AutoEqParser
import io.github.icenux.ekval.data.autoeq.ImportError
import io.github.icenux.ekval.data.autoeq.ImportException
import io.github.icenux.ekval.data.model.CorrectionSource
import java.io.IOException

/** The two forms AutoEq publishes a correction in. */
enum class CorrectionFormat { PARAMETRIC, GRAPHIC }

val CorrectionSource.format: CorrectionFormat
    get() = when (this) {
        is CorrectionSource.Parametric -> CorrectionFormat.PARAMETRIC
        is CorrectionSource.Graphic -> CorrectionFormat.GRAPHIC
    }

/** A correction waiting in the preview before it is applied; the catalog offers both formats. */
data class CorrectionCandidate(
    val name: String,
    val sources: Map<CorrectionFormat, CorrectionSource>,
    val format: CorrectionFormat = sources.keys.first()
) {
    val source: CorrectionSource get() = sources.getValue(format)
}

/** Reads a correction file picked by the user. Returns the candidate or the reason it was refused. */
fun readCorrectionFile(resolver: ContentResolver, uri: Uri): Result<CorrectionCandidate> = try {
    val text = resolver.openInputStream(uri)?.reader()?.use(::readLimited) ?: throw IOException("no stream")
    val source = AutoEqParser.parse(text)
    val name = AutoEqParser.nameFromFile(displayName(resolver, uri) ?: "")
    Result.success(CorrectionCandidate(name, mapOf(source.format to source)))
} catch (e: ImportException) {
    Result.failure(e)
} catch (e: IOException) {
    Result.failure(ImportException(ImportError.EMPTY_OR_TOO_LARGE, e.message ?: "unreadable"))
} catch (e: SecurityException) {
    Result.failure(ImportException(ImportError.EMPTY_OR_TOO_LARGE, e.message ?: "not allowed"))
}

/** Reads at most one character more than a correction file may have, so a huge file is noticed but not loaded. */
private fun readLimited(reader: java.io.Reader): String {
    val buffer = CharArray(AutoEqParser.MAX_CHARS + 1)
    var length = 0
    while (length < buffer.size) {
        val read = reader.read(buffer, length, buffer.size - length)
        if (read < 0) break
        length += read
    }
    return String(buffer, 0, length)
}

private fun displayName(resolver: ContentResolver, uri: Uri): String? =
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
