package com.mechanicel.tomsdarts.ui.friends

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mechanicel.tomsdarts.R
import com.mechanicel.tomsdarts.online.AdPlacement
import com.mechanicel.tomsdarts.ui.ads.OnlineAdBanner
import com.mechanicel.tomsdarts.online.FriendCodes
import com.mechanicel.tomsdarts.online.FriendEntry
import com.mechanicel.tomsdarts.ui.theme.TomsDartsTheme
import kotlinx.coroutines.launch

/**
 * Callbacks des Freunde-Bildschirms fuer die zustandslose [FriendsScreenContent].
 *
 * @param onBack Zurueck zum Konto (TopAppBar, System-Zurueck, „Zum Konto").
 * @param onCopyCode Eigenen Code kopieren; liefert `true`, wenn die App selbst
 *   eine Bestaetigung zeigen soll (vor Android 13 ohne System-Hinweis).
 * @param onShareCode Eigenen Code ueber das Teilen-Menue weitergeben.
 */
data class FriendsScreenCallbacks(
    val onBack: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onCodeInputChange: (String) -> Unit = {},
    val onSendRequest: () -> Unit = {},
    val onAccept: (String) -> Unit = {},
    val onDecline: (String) -> Unit = {},
    val onCancelRequest: (String) -> Unit = {},
    val onRemoveFriend: (String) -> Unit = {},
    val onCopyCode: (String) -> Boolean = { false },
    val onShareCode: (String) -> Unit = {},
    val onMessageShown: () -> Unit = {},
)

/**
 * Einstiegspunkt des Freunde-Bildschirms (ADR-0045, nur angemeldet ueber den
 * Konto-Screen erreichbar).
 */
@Composable
fun FriendsScreen(
    onBack: () -> Unit,
    viewModel: FriendsViewModel = viewModel(factory = FriendsViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val codeInput by viewModel.codeInput.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val clipLabel = stringResource(R.string.friends_clip_label)
    val shareTemplate = stringResource(R.string.friends_share_text)
    val shareChooser = stringResource(R.string.friends_share_chooser)
    // ViewModel ist Activity-weit: bei jedem Betreten neu laden (nicht nur beim ersten).
    LaunchedEffect(viewModel) { viewModel.onScreenEntered() }
    FriendsScreenContent(
        uiState = uiState,
        message = message,
        codeInput = codeInput,
        callbacks = FriendsScreenCallbacks(
            onBack = onBack,
            onRefresh = viewModel::refresh,
            onCodeInputChange = viewModel::onCodeInputChange,
            onSendRequest = viewModel::sendRequest,
            onAccept = viewModel::accept,
            onDecline = viewModel::decline,
            onCancelRequest = viewModel::cancel,
            onRemoveFriend = viewModel::remove,
            onCopyCode = { code -> copyToClipboard(context, clipLabel, FriendCodes.format(code)) },
            onShareCode = { code ->
                shareText(context, shareTemplate.format(FriendCodes.format(code)), shareChooser)
            },
            onMessageShown = viewModel::onMessageShown,
        ),
        adBanner = { OnlineAdBanner(AdPlacement.FRIENDS) },
    )
}

/** Kopiert [text]; liefert `true`, wenn die App selbst bestaetigen soll (< Android 13). */
private fun copyToClipboard(context: Context, label: String, text: String): Boolean {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return false
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
}

private fun shareText(context: Context, text: String, chooserTitle: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(
        Intent.createChooser(send, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

/**
 * Zustandsloser Bildschirminhalt der Freunde: Laden, Hinweise (abgemeldet,
 * kein Profil), Fehler mit „Erneut versuchen" (offline mit eigener Meldung)
 * und der geladene Stand mit Code, Hinzufuegen, Anfragen und Freundesliste.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsScreenContent(
    uiState: FriendsUiState,
    message: FriendsMessage?,
    codeInput: String,
    callbacks: FriendsScreenCallbacks,
    modifier: Modifier = Modifier,
    adBanner: @Composable () -> Unit = {},
) {
    BackHandler(onBack = callbacks.onBack)
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val messageText = message?.let { stringResource(it.textRes()) }
    LaunchedEffect(message) {
        if (messageText != null) {
            try {
                snackbarHostState.showSnackbar(messageText)
            } finally {
                callbacks.onMessageShown()
            }
        }
    }
    val copiedText = stringResource(R.string.friends_msg_copied)
    var removeUid by rememberSaveable { mutableStateOf<String?>(null) }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.friends_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    TextButton(onClick = callbacks.onBack) {
                        Text(stringResource(R.string.game_back))
                    }
                },
                actions = {
                    if (uiState is FriendsUiState.Content) {
                        TextButton(onClick = callbacks.onRefresh, enabled = !uiState.busy) {
                            Text(stringResource(R.string.friends_refresh))
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        // Werbung nur hier im Online-Bereich (ADR-0047); Previews/Tests bleiben leer.
        bottomBar = adBanner,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            when (uiState) {
                FriendsUiState.Loading -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) { BusyIndicator(Modifier.size(48.dp)) }
                FriendsUiState.SignedOut -> HintContent(
                    text = stringResource(R.string.friends_signed_out),
                    buttonText = stringResource(R.string.friends_to_account),
                    onClick = callbacks.onBack,
                )
                FriendsUiState.NeedsProfile -> HintContent(
                    text = stringResource(R.string.friends_needs_profile),
                    buttonText = stringResource(R.string.friends_to_account),
                    onClick = callbacks.onBack,
                )
                is FriendsUiState.Error -> HintContent(
                    text = stringResource(
                        if (uiState.offline) R.string.friends_error_offline else R.string.friends_error_generic,
                    ),
                    buttonText = stringResource(R.string.friends_retry),
                    onClick = callbacks.onRefresh,
                )
                is FriendsUiState.Content -> LoadedContent(
                    state = uiState,
                    codeInput = codeInput,
                    callbacks = callbacks,
                    onCopy = {
                        if (callbacks.onCopyCode(uiState.ownFriendCode)) {
                            scope.launch { snackbarHostState.showSnackbar(copiedText) }
                        }
                    },
                    onRemoveClick = { removeUid = it },
                )
            }
        }
    }
    val content = uiState as? FriendsUiState.Content
    val toRemove = removeUid?.let { uid -> content?.friends?.firstOrNull { it.uid == uid } }
    if (toRemove != null) {
        AlertDialog(
            onDismissRequest = { removeUid = null },
            title = { Text(stringResource(R.string.friends_remove_title)) },
            text = {
                Text(stringResource(R.string.friends_remove_message, toRemove.nameOrUnknown()))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        removeUid = null
                        callbacks.onRemoveFriend(toRemove.uid)
                    },
                ) {
                    Text(
                        text = stringResource(R.string.friends_remove_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { removeUid = null }) {
                    Text(stringResource(R.string.friends_remove_cancel))
                }
            },
        )
    }
}

@Composable
private fun HintContent(text: String, buttonText: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onClick) { Text(buttonText) }
    }
}

@Composable
private fun LoadedContent(
    state: FriendsUiState.Content,
    codeInput: String,
    callbacks: FriendsScreenCallbacks,
    onCopy: () -> Unit,
    onRemoveClick: (String) -> Unit,
) {
    val enabled = !state.busy
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp),
    ) {
        item(key = "section-code") { SectionHeader(stringResource(R.string.friends_section_code)) }
        item(key = "code") {
            val formatted = FriendCodes.format(state.ownFriendCode)
            val description = stringResource(R.string.friends_code_cd, formatted.toCharArray().joinToString(" "))
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formatted,
                        style = MaterialTheme.typography.headlineMedium,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.semantics { contentDescription = description },
                    )
                    if (state.busy) BusyIndicator(Modifier.padding(start = 16.dp).size(24.dp))
                }
                BodyText(stringResource(R.string.friends_code_hint), horizontalPadding = false)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onCopy) { Text(stringResource(R.string.friends_copy)) }
                    OutlinedButton(onClick = { callbacks.onShareCode(state.ownFriendCode) }) {
                        Text(stringResource(R.string.friends_share))
                    }
                }
            }
        }
        item(key = "section-add") { SectionHeader(stringResource(R.string.friends_section_add)) }
        item(key = "add") {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = callbacks.onCodeInputChange,
                    label = { Text(stringResource(R.string.friends_code_input)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Send,
                    ),
                    keyboardActions = KeyboardActions(onSend = { if (enabled) callbacks.onSendRequest() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = callbacks.onSendRequest,
                    enabled = enabled && codeInput.isNotBlank(),
                ) { Text(stringResource(R.string.friends_send_request)) }
            }
        }
        if (state.incoming.isNotEmpty()) {
            item(key = "section-incoming") { SectionHeader(stringResource(R.string.friends_section_incoming)) }
            items(state.incoming, key = { "in-${it.uid}" }) { entry ->
                EntryRow(entry) {
                    TextButton(onClick = { callbacks.onDecline(entry.uid) }, enabled = enabled) {
                        Text(stringResource(R.string.friends_decline))
                    }
                    Button(onClick = { callbacks.onAccept(entry.uid) }, enabled = enabled) {
                        Text(stringResource(R.string.friends_accept))
                    }
                }
            }
        }
        if (state.outgoing.isNotEmpty()) {
            item(key = "section-outgoing") { SectionHeader(stringResource(R.string.friends_section_outgoing)) }
            items(state.outgoing, key = { "out-${it.uid}" }) { entry ->
                EntryRow(entry) {
                    TextButton(onClick = { callbacks.onCancelRequest(entry.uid) }, enabled = enabled) {
                        Text(stringResource(R.string.friends_cancel_request))
                    }
                }
            }
        }
        item(key = "section-friends") { SectionHeader(stringResource(R.string.friends_section_friends)) }
        if (state.friends.isEmpty()) {
            item(key = "friends-empty") { BodyText(stringResource(R.string.friends_empty)) }
        }
        items(state.friends, key = { "friend-${it.uid}" }) { entry ->
            EntryRow(entry) {
                TextButton(onClick = { onRemoveClick(entry.uid) }, enabled = enabled) {
                    Text(
                        text = stringResource(R.string.friends_remove),
                        color = if (enabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Listeneintrag mit Name, Code und Aktionen ([actions]) rechts. */
@Composable
private fun EntryRow(entry: FriendEntry, actions: @Composable () -> Unit) {
    ListItem(
        headlineContent = {
            Text(text = entry.nameOrUnknown(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = entry.friendCode?.let { code -> { Text(FriendCodes.format(code)) } },
        trailingContent = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) { actions() }
        },
    )
}

@Composable
private fun FriendEntry.nameOrUnknown(): String =
    displayName ?: stringResource(R.string.friends_unknown_player)

/** Abschnitts-Ueberschrift (fuer TalkBack als Heading markiert). */
@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun BodyText(text: String, horizontalPadding: Boolean = true) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = if (horizontalPadding) 16.dp else 0.dp, vertical = 8.dp),
    )
}

@Composable
private fun BusyIndicator(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.friends_busy_cd)
    CircularProgressIndicator(modifier = modifier.semantics { contentDescription = description })
}

/** Text-Ressource je [FriendsMessage]. */
@StringRes
internal fun FriendsMessage.textRes(): Int = when (this) {
    FriendsMessage.REQUEST_SENT -> R.string.friends_msg_request_sent
    FriendsMessage.NOW_FRIENDS -> R.string.friends_msg_now_friends
    FriendsMessage.INVALID_CODE -> R.string.friends_msg_invalid_code
    FriendsMessage.UNKNOWN_CODE -> R.string.friends_msg_unknown_code
    FriendsMessage.OWN_CODE -> R.string.friends_msg_own_code
    FriendsMessage.ALREADY_FRIENDS -> R.string.friends_msg_already_friends
    FriendsMessage.ALREADY_SENT -> R.string.friends_msg_already_sent
    FriendsMessage.ACCEPTED -> R.string.friends_msg_accepted
    FriendsMessage.DECLINED -> R.string.friends_msg_declined
    FriendsMessage.CANCELLED -> R.string.friends_msg_cancelled
    FriendsMessage.REMOVED -> R.string.friends_msg_removed
    FriendsMessage.NETWORK_ERROR -> R.string.friends_msg_network
    FriendsMessage.ACTION_FAILED -> R.string.friends_msg_failed
}

// --- Previews ---

private val previewContent = FriendsUiState.Content(
    ownFriendCode = "ABCD2345",
    friends = listOf(FriendEntry("u2", "Anna", "QRST6789"), FriendEntry("u3", null, null)),
    incoming = listOf(FriendEntry("u4", "Ben", "HJKM2345")),
    outgoing = listOf(FriendEntry("u5", "Carla", "NPQR3456")),
)

@Preview(showBackground = true, name = "Geladen")
@Composable
private fun FriendsContentPreview() {
    TomsDartsTheme {
        FriendsScreenContent(previewContent, null, "", FriendsScreenCallbacks())
    }
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Dunkel, leer")
@Composable
private fun FriendsEmptyPreview() {
    TomsDartsTheme {
        FriendsScreenContent(
            previewContent.copy(friends = emptyList(), incoming = emptyList(), outgoing = emptyList()),
            null,
            "",
            FriendsScreenCallbacks(),
        )
    }
}

@Preview(showBackground = true, name = "Offline")
@Composable
private fun FriendsOfflinePreview() {
    TomsDartsTheme {
        FriendsScreenContent(FriendsUiState.Error(offline = true), null, "", FriendsScreenCallbacks())
    }
}
