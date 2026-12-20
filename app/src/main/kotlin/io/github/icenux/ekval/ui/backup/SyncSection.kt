package io.github.icenux.ekval.ui.backup

import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.icenux.ekval.R
import io.github.icenux.ekval.sync.LocalNetwork
import io.github.icenux.ekval.sync.SyncAccount
import io.github.icenux.ekval.sync.SyncError
import io.github.icenux.ekval.sync.WebDav
import io.github.icenux.ekval.ui.MainViewModel
import io.github.icenux.ekval.ui.components.InfoCard
import io.github.icenux.ekval.ui.components.LinkRow
import io.github.icenux.ekval.ui.components.SectionCard
import io.github.icenux.ekval.ui.components.SectionHeading

/** The WebDAV part of the backup page: the account, the last sync and the buttons. */
@Composable
fun SyncSection(viewModel: MainViewModel) {
    val state by viewModel.syncState.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    SectionHeading(stringResource(R.string.sync_title))
    SectionCard {
        val server = state.server
        if (server != null && state.needsPassword) {
            // The account is kept, but without a password that can be read nothing can sync.
            InfoCard(
                title = stringResource(R.string.sync_password_lost_title),
                text = stringResource(R.string.sync_password_lost_text, server),
                icon = R.drawable.ic_error,
                error = true,
                actionLabel = stringResource(R.string.sync_password_enter),
                onAction = { editing = true },
                modifier = Modifier.padding(horizontal = 12.dp)
            )
            LinkRow(
                title = stringResource(R.string.sync_remove),
                subtitle = stringResource(R.string.sync_remove_subtitle),
                icon = R.drawable.ic_close,
                onClick = { removing = true }
            )
        } else if (server == null) {
            LinkRow(
                title = stringResource(R.string.sync_setup),
                subtitle = stringResource(R.string.sync_setup_subtitle),
                icon = R.drawable.ic_cloud,
                onClick = { editing = true }
            )
        } else {
            LinkRow(
                title = server,
                subtitle = stringResource(R.string.sync_account_user, state.user.orEmpty()),
                icon = R.drawable.ic_cloud,
                onClick = { editing = true }
            )
            val status = state.status
            val last = when {
                state.running -> stringResource(R.string.sync_running)

                status == null -> stringResource(R.string.sync_never)

                else -> {
                    val time = DateUtils.getRelativeTimeSpanString(status.at).toString()
                    status.error?.let { stringResource(R.string.sync_last_failed, time, stringResource(it.text)) }
                        ?: time
                }
            }
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                LinkRow(
                    title = stringResource(R.string.sync_now),
                    subtitle = stringResource(R.string.sync_last, last),
                    icon = R.drawable.ic_sync,
                    onClick = { if (!state.running) viewModel.syncNow() }
                )
            }
            LinkRow(
                title = stringResource(R.string.sync_remove),
                subtitle = stringResource(R.string.sync_remove_subtitle),
                icon = R.drawable.ic_close,
                onClick = { removing = true }
            )
        }
    }
    if (removing) {
        AlertDialog(
            onDismissRequest = { removing = false },
            title = { Text(stringResource(R.string.sync_remove_title)) },
            text = { Text(stringResource(R.string.sync_remove_text)) },
            confirmButton = {
                TextButton(onClick = {
                    removing = false
                    viewModel.removeSync()
                }) { Text(stringResource(R.string.sync_remove)) }
            },
            dismissButton = {
                TextButton(onClick = { removing = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
    if (editing) {
        SyncAccountDialog(
            initialServer = state.server.orEmpty(),
            initialFolder = state.folder ?: DEFAULT_FOLDER,
            initialUser = state.user.orEmpty(),
            onTest = viewModel::testSync,
            onSave = { account, onFailure ->
                viewModel.saveSync(account) { saved -> if (saved) editing = false else onFailure() }
            },
            mustAskLocalNetwork = viewModel::mustAskLocalNetwork,
            onDismiss = { editing = false }
        )
    }
}

@Composable
private fun SyncAccountDialog(
    initialServer: String,
    initialFolder: String,
    initialUser: String,
    onTest: (SyncAccount, (SyncError?) -> Unit) -> Unit,
    onSave: (SyncAccount, onFailure: () -> Unit) -> Unit,
    mustAskLocalNetwork: (String, (Boolean) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    var server by rememberSaveable { mutableStateOf(initialServer.ifEmpty { ADDRESS_PREFIX }) }
    var folder by rememberSaveable { mutableStateOf(initialFolder) }
    var user by rememberSaveable { mutableStateOf(initialUser) }
    // The password is not kept in saved state, so it never lands in a bundle on disk.
    var password by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    // A test's result belongs to the details it tested: editing any of them clears it.
    var result by remember(server, folder, user, password) { mutableStateOf<Result<SyncError?>?>(null) }
    var notStored by remember(password) { mutableStateOf(false) }
    val account = SyncAccount(server.trim(), folder.trim(), user.trim(), password)
    var afterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }
    val askLocalNetwork = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Refused, the sync to a home server fails with a network error, which the dialog shows.
        afterPermission?.invoke()
        afterPermission = null
    }

    /** Runs [action] once the app may reach the server: on Android 17 a home server needs a permission. */
    fun withLocalNetwork(action: () -> Unit) {
        mustAskLocalNetwork(account.server) { ask ->
            if (ask) {
                afterPermission = action
                askLocalNetwork.launch(LocalNetwork.PERMISSION)
            } else {
                action()
            }
        }
    }
    val complete = WebDav.isHttpsAddress(account.server) && account.user.isNotEmpty() && password.isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sync_setup)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AddressField(server, account.server) { server = it }
                AccountField(R.string.sync_folder, folder, KeyboardType.Uri) { folder = it }
                AccountField(R.string.sync_user, user, KeyboardType.Email) { user = it }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.sync_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    enabled = complete && !testing,
                    onClick = {
                        testing = true
                        result = null
                        withLocalNetwork {
                            onTest(account) {
                                testing = false
                                result = Result.success(it)
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.sync_test)) }
                DialogMessage(notStored = notStored, testing = testing, result = result)
            }
        },
        confirmButton = {
            TextButton(enabled = complete, onClick = { withLocalNetwork { onSave(account) { notStored = true } } }) {
                Text(stringResource(R.string.sync_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        }
    )
}

/** The server address; an address the app cannot use says so below the field. */
@Composable
private fun AddressField(value: String, trimmed: String, onChange: (String) -> Unit) {
    // An untouched field holds only the prefix; that is not yet an address worth a remark.
    val unusable = !WebDav.isHttpsAddress(trimmed) && trimmed.isNotEmpty() && trimmed != ADDRESS_PREFIX
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.sync_server)) },
        singleLine = true,
        isError = unusable,
        supportingText = if (unusable) {
            { Text(stringResource(R.string.sync_error_not_https)) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        modifier = Modifier.fillMaxWidth()
    )
}

/** What came of the last test or save in the account dialog, if anything. */
@Composable
private fun DialogMessage(notStored: Boolean, testing: Boolean, result: Result<SyncError?>?) {
    val error = result?.getOrNull()
    val message = when {
        notStored -> stringResource(R.string.sync_error_keystore)
        testing -> stringResource(R.string.sync_testing)
        result == null -> null
        error == null -> stringResource(R.string.sync_test_ok)
        else -> stringResource(error.text)
    } ?: return
    val failed = notStored || error != null
    Text(
        message,
        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    )
}

@Composable
private fun AccountField(label: Int, value: String, type: KeyboardType, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type),
        modifier = Modifier.fillMaxWidth()
    )
}

/** The folder a new account syncs into. */
private const val DEFAULT_FOLDER = "Ekval"

/** What the address field of a new account starts with. */
private const val ADDRESS_PREFIX = "https://"

/** What the user reads about a failed sync. */
val SyncError.text: Int
    get() = when (this) {
        SyncError.NETWORK -> R.string.sync_error_network
        SyncError.AUTH -> R.string.sync_error_auth
        SyncError.NOT_FOUND -> R.string.sync_error_not_found
        SyncError.SERVER -> R.string.sync_error_server
        SyncError.NEWER -> R.string.sync_error_newer
        SyncError.INVALID -> R.string.sync_error_invalid
        SyncError.NOT_HTTPS -> R.string.sync_error_not_https
    }
