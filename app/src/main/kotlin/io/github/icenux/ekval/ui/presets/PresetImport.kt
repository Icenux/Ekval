package io.github.icenux.ekval.ui.presets

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import io.github.icenux.ekval.data.model.Preset
import io.github.icenux.ekval.data.store.NewerSchemaException
import io.github.icenux.ekval.data.store.PresetJson
import java.io.File
import java.io.IOException
import kotlinx.serialization.SerializationException

/** What came of importing a preset file. */
sealed interface PresetImport {
    data class Added(val preset: Preset) : PresetImport

    /** Written by a newer version of the app. */
    data object Newer : PresetImport

    /** Not an Ekval preset, damaged, or unreadable. */
    data object Invalid : PresetImport
}

/** Presets are small; anything larger is not one. */
private const val MAX_BYTES = 512 * 1024

fun readPresetFile(resolver: ContentResolver, uri: Uri): PresetImport = try {
    val bytes = resolver.openInputStream(uri)?.use { it.readNBytes(MAX_BYTES + 1) } ?: throw IOException("no stream")
    if (bytes.size > MAX_BYTES) {
        PresetImport.Invalid
    } else {
        PresetImport.Added(PresetJson.decode(bytes.decodeToString()))
    }
} catch (ignored: NewerSchemaException) {
    PresetImport.Newer
} catch (ignored: SerializationException) {
    PresetImport.Invalid
} catch (ignored: IOException) {
    PresetImport.Invalid
} catch (ignored: SecurityException) {
    PresetImport.Invalid
}

/**
 * Writes [preset] to the share folder and returns a share sheet for it; null when the file could
 * not be written. It writes a file, so it belongs off the main thread.
 */
fun sharePresetIntent(context: Context, preset: Preset, chooserTitle: String): Intent? {
    val uri = try {
        val folder = File(context.cacheDir, "shared").apply { mkdirs() }
        folder.listFiles()?.forEach { it.delete() }
        val file = File(folder, PresetJson.fileName(preset.name)).apply { writeText(PresetJson.encode(preset)) }
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    } catch (ignored: IOException) {
        return null
    } catch (ignored: IllegalArgumentException) {
        // The file provider does not cover the folder; nothing the user could change.
        return null
    }
    val send = Intent(Intent.ACTION_SEND)
        .setType("application/json")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, preset.name)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(send, chooserTitle)
}
