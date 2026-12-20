package io.github.icenux.ekval.ui.backup

import android.content.ContentResolver
import android.net.Uri
import io.github.icenux.ekval.data.model.Settings
import io.github.icenux.ekval.data.store.BackupFile
import io.github.icenux.ekval.data.store.BackupJson
import io.github.icenux.ekval.data.store.BackupParts
import io.github.icenux.ekval.data.store.NewerSchemaException
import java.io.IOException
import kotlinx.serialization.SerializationException

/** What came of reading a backup file. */
sealed interface BackupRead {
    data class Ready(val backup: BackupFile) : BackupRead

    /** Written by a newer version of the app. */
    data object Newer : BackupRead

    /** Not an Ekval backup, damaged, or unreadable. */
    data object Invalid : BackupRead
}

/** A backup with many presets is still far below this. */
private const val MAX_BYTES = 8 * 1024 * 1024

fun readBackupFile(resolver: ContentResolver, uri: Uri): BackupRead = try {
    val bytes = resolver.openInputStream(uri)?.use { it.readNBytes(MAX_BYTES + 1) } ?: throw IOException("no stream")
    if (bytes.size > MAX_BYTES) BackupRead.Invalid else BackupRead.Ready(BackupJson.decode(bytes.decodeToString()))
} catch (ignored: NewerSchemaException) {
    BackupRead.Newer
} catch (ignored: SerializationException) {
    BackupRead.Invalid
} catch (ignored: IOException) {
    BackupRead.Invalid
} catch (ignored: SecurityException) {
    BackupRead.Invalid
}

/** Writes the [parts] of [settings] to [uri]; false when the file could not be written. */
fun writeBackupFile(resolver: ContentResolver, uri: Uri, settings: Settings, parts: BackupParts): Boolean = try {
    val stream = resolver.openOutputStream(uri, "wt") ?: throw IOException("no stream")
    stream.use { it.write(BackupJson.encode(settings, parts).encodeToByteArray()) }
    true
} catch (ignored: IOException) {
    false
} catch (ignored: SecurityException) {
    false
}
