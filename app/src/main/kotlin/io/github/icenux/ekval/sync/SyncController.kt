package io.github.icenux.ekval.sync

import android.content.Context
import io.github.icenux.ekval.data.store.SettingsStore
import io.github.icenux.ekval.log.EventLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the backup page shows about the sync. */
data class SyncState(
    val server: String? = null,
    val user: String? = null,
    val status: SyncStatus? = null,
    val running: Boolean = false
)

/** The WebDAV sync of the app: its account, its state and when it runs. */
class SyncController(
    private val context: Context,
    private val settings: SettingsStore,
    private val log: EventLog,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val accounts = SyncAccountStore(context)
    private val mutableState = MutableStateFlow(SyncState())
    private val lock = Mutex()
    val state: StateFlow<SyncState> = mutableState.asStateFlow()

    /** Shows the saved account, syncs once now and again after every change of a profile or preset. */
    fun start(scope: CoroutineScope) {
        scope.launch(Dispatchers.IO) {
            refresh()
            if (accounts.load() != null) {
                SyncWorker.schedulePeriodic(context)
                SyncWorker.schedule(context, 0)
            }
        }
        scope.launch {
            settings.settings.map { it.changes to it.removed }.distinctUntilChanged().drop(1).collect {
                if (mutableState.value.server != null) SyncWorker.schedule(context, CHANGE_DELAY_S)
            }
        }
    }

    /** Checks the account against the server without saving it; null when it works. */
    suspend fun test(account: SyncAccount): SyncError? = withContext(Dispatchers.IO) {
        try {
            WebDav(account).run {
                ensureFolder()
                read()
            }
            null
        } catch (e: WebDavException) {
            e.error
        } catch (ignored: java.io.IOException) {
            SyncError.NETWORK
        }
    }

    suspend fun save(account: SyncAccount) = withContext(Dispatchers.IO) {
        accounts.save(account)
        refresh()
        SyncWorker.schedulePeriodic(context)
        SyncWorker.schedule(context, 0)
    }

    /** Stops syncing and forgets the account; the file on the server stays. */
    suspend fun remove() = withContext(Dispatchers.IO) {
        SyncWorker.cancel(context)
        accounts.clear()
        refresh()
    }

    fun syncSoon() = SyncWorker.schedule(context, 0)

    /** One sync now; null when it went through or there is no account. */
    suspend fun runNow(): SyncError? = lock.withLock {
        val account = withContext(Dispatchers.IO) { accounts.load() } ?: return null
        mutableState.value = mutableState.value.copy(running = true)
        val error = withContext(Dispatchers.IO) {
            runCatching { WebDav(account).ensureFolder() }
            Synchronizer(settings, WebDav(account)).run()
        }
        withContext(Dispatchers.IO) { accounts.saveStatus(SyncStatus(clock(), error)) }
        // The kind of failure only: the log never holds the address or the account.
        log.add(if (error == null) "sync: done" else "sync: failed, ${error.name.lowercase()}")
        refresh()
        return error
    }

    private fun refresh() {
        val account = accounts.load()
        mutableState.value = SyncState(account?.server, account?.user, accounts.status(), running = false)
    }

    private companion object {
        const val CHANGE_DELAY_S = 30L
    }
}
