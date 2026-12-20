package io.github.icenux.ekval.sync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Where and as whom the app synchronizes. */
data class SyncAccount(val server: String, val folder: String, val user: String, val password: String) {
    /** Never shows the password, for example in a crash report. */
    override fun toString(): String = "SyncAccount(server=$server, folder=$folder, user=$user)"

    companion object {
        const val FILE_NAME = "ekval-sync.json"
    }
}

/** The result of the last synchronization, shown on the backup page. */
data class SyncStatus(val at: Long, val error: SyncError?)

enum class SyncError { NETWORK, AUTH, NOT_FOUND, SERVER, NEWER, INVALID, NOT_HTTPS }

/**
 * Keeps the sync account in a preferences file that is never backed up. The password is encrypted
 * with a key from the Android Keystore, which never leaves the device.
 */
class SyncAccountStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): SyncAccount? {
        val server = prefs.getString(SERVER, null) ?: return null
        val password = prefs.getString(PASSWORD, null)?.let(::decrypt) ?: return null
        return SyncAccount(server, prefs.getString(FOLDER, "").orEmpty(), prefs.getString(USER, "").orEmpty(), password)
    }

    /**
     * The saved account without its password when that can no longer be read, for example after
     * the lock screen was reset or the Keystore failed; null when there is no such account.
     */
    fun locked(): SyncAccount? {
        val server = prefs.getString(SERVER, null) ?: return null
        if (load() != null) return null
        return SyncAccount(server, prefs.getString(FOLDER, "").orEmpty(), prefs.getString(USER, "").orEmpty(), "")
    }

    /** Saves [account]; false when the Keystore could not encrypt the password, and then nothing changes. */
    fun save(account: SyncAccount): Boolean {
        // A key that can no longer read the saved password is of no use: it is dropped and a new one made.
        val sealed = keystoreOrNull { encrypt(account.password) }
            ?: keystoreOrNull {
                if (load() != null) return false
                keyStore().deleteEntry(KEY_ALIAS)
                encrypt(account.password)
            }
            ?: return false
        prefs.edit {
            putString(SERVER, account.server)
            putString(FOLDER, account.folder)
            putString(USER, account.user)
            putString(PASSWORD, sealed)
        }
        return true
    }

    fun clear() {
        prefs.edit { clear() }
        keystoreOrNull { keyStore().deleteEntry(KEY_ALIAS) }
    }

    fun status(): SyncStatus? {
        val at = prefs.getLong(STATUS_AT, 0L).takeIf { it > 0 } ?: return null
        val error = prefs.getString(STATUS_ERROR, null)?.let { name ->
            SyncError.entries.firstOrNull { it.name == name }
        }
        return SyncStatus(at, error)
    }

    fun saveStatus(status: SyncStatus) {
        prefs.edit {
            putLong(STATUS_AT, status.at)
            putString(STATUS_ERROR, status.error?.name)
        }
    }

    private fun encrypt(text: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.iv + cipher.doFinal(text.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(sealed, Base64.NO_WRAP)
    }

    /**
     * Null when the password cannot be read: the key is gone, for example after the device's lock
     * screen was reset, or the Keystore fails. A missing key is not made anew here, as a new one
     * could not read the password either.
     */
    private fun decrypt(stored: String): String? = keystoreOrNull {
        val key = existingKey() ?: return@keystoreOrNull null
        val sealed = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
        String(cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES), Charsets.UTF_8)
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private fun existingKey(): SecretKey? =
        (keyStore().getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey

    private fun key(): SecretKey {
        existingKey()?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build()
        )
        return generator.generateKey()
    }

    /**
     * Runs [block] and gives null instead of a failure of the Keystore or of the stored text. The
     * Keystore reports some failures as checked exceptions, others as [ProviderException] or
     * [IllegalStateException]; none of them may crash the app.
     */
    private inline fun <T> keystoreOrNull(block: () -> T?): T? = try {
        block()
    } catch (ignored: GeneralSecurityException) {
        null
    } catch (ignored: IOException) {
        null
    } catch (ignored: ProviderException) {
        null
    } catch (ignored: IllegalArgumentException) {
        null
    } catch (ignored: IllegalStateException) {
        null
    }

    private companion object {
        /** Not in the backup rules, so Android never copies it. */
        const val PREFS = "sync"
        const val SERVER = "server"
        const val FOLDER = "folder"
        const val USER = "user"
        const val PASSWORD = "password"
        const val STATUS_AT = "status_at"
        const val STATUS_ERROR = "status_error"
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "ekval-sync"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val TAG_BITS = 128
        const val IV_BYTES = 12
    }
}
