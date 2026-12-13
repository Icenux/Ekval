package io.github.icenux.ekval.backup

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.os.ParcelFileDescriptor
import io.github.icenux.ekval.data.store.SettingsJson
import io.github.icenux.ekval.data.store.SettingsStore
import java.io.File
import java.io.IOException
import kotlinx.serialization.SerializationException

/**
 * Android's backup of the app's files, which the user can turn off in the app. What is copied is
 * set by the backup rules in res/xml; this agent only decides whether anything is.
 */
class EkvalBackupAgent : BackupAgent() {
    override fun onFullBackup(data: FullBackupDataOutput) {
        if (enabled()) super.onFullBackup(data)
    }

    // The app uses full backups only; the key-value calls never come.
    override fun onBackup(oldState: ParcelFileDescriptor?, data: BackupDataOutput?, newState: ParcelFileDescriptor?) =
        Unit

    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, newState: ParcelFileDescriptor?) = Unit

    /** The agent runs without the app's own Application, so it reads the setting from the file. */
    private fun enabled(): Boolean = try {
        SettingsJson.decode(File(filesDir, "datastore/${SettingsStore.FILE_NAME}").readText()).autoBackup
    } catch (ignored: IOException) {
        true
    } catch (ignored: SerializationException) {
        true
    }
}
