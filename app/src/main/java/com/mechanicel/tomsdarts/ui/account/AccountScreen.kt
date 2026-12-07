package com.mechanicel.tomsdarts.ui.account

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mechanicel.tomsdarts.R
import com.mechanicel.tomsdarts.data.entity.Player
import com.mechanicel.tomsdarts.ui.ads.findActivity
import com.mechanicel.tomsdarts.ui.theme.TomsDartsTheme

/**
 * Buendelt die Callbacks des Konto-Bildschirms fuer die zustandslose
 * [AccountScreenContent], damit diese @Preview-faehig bleibt.
 *
 * @param onBack Zurueck zu den Einstellungen (TopAppBar und System-Zurueck).
 * @param onSignIn „Mit Google anmelden" getippt.
 * @param onSignOut „Abmelden" getippt.
 * @param onDeleteAccount Konto-Loeschung im Dialog bestaetigt.
 * @param onLinkPlayer Lokalen Spieler als „mein Profil" gewaehlt.
 * @param onMessageShown Meldung wurde angezeigt.
 * @param onOpenFriends Freunde-Screen oeffnen (nur angemeldet sichtbar, ADR-0045).
 * @param onShareStatsChange Schalter „Statistik teilen" umgelegt (ADR-0046).
 * @param onOpenLeaderboard Leaderboard oeffnen (nur angemeldet sichtbar, ADR-0046).
 * @param onOpenAdPrivacy Datenschutz-Einstellungen der Werbung (nur angemeldet, ADR-0047).
 */
data class AccountScreenCallbacks(
    val onBack: () -> Unit = {},
    val onSignIn: () -> Unit = {},
    val onSignOut: () -> Unit = {},
    val onDeleteAccount: () -> Unit = {},
    val onLinkPlayer: (Long) -> Unit = {},
    val onMessageShown: () -> Unit = {},
    val onOpenFriends: () -> Unit = {},
    val onShareStatsChange: (Boolean) -> Unit = {},
    val onOpenLeaderboard: () -> Unit = {},
    val onOpenAdPrivacy: () -> Unit = {},
)

/**
 * Einstiegspunkt des Konto-Bildschirms (ADR-0044, strikt opt-in, nur ueber die
 * Einstellungen erreichbar). Reicht den Activity-Context an den Credential
 * Manager durch (nur fuer die Dauer der Anfrage) und delegiert an die
 * zustandslose [AccountScreenContent].
 *
 * @param onBack Navigation zurueck zu den Einstellungen.
 * @param onOpenFriends Navigation zum Freunde-Screen (nur angemeldet angeboten).
 * @param onOpenLeaderboard Navigation zum Leaderboard (nur angemeldet angeboten).
 */
@Composable
fun AccountScreen(
    onBack: () -> Unit,
    onOpenFriends: () -> Unit = {},
    onOpenLeaderboard: () -> Unit = {},
    viewModel: AccountViewModel = viewModel(factory = AccountViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    // LocalContext ist in der App die MainActivity (Credential Manager braucht sie).
    val activityContext = LocalContext.current
    AccountScreenContent(
        uiState = uiState,
        message = message,
        callbacks = AccountScreenCallbacks(
            onBack = onBack,
            onSignIn = { viewModel.signIn(activityContext) },
            onSignOut = viewModel::signOut,
            onDeleteAccount = { viewModel.deleteAccount(activityContext) },
            onLinkPlayer = viewModel::linkPlayer,
            onMessageShown = viewModel::onMessageShown,
            onOpenFriends = onOpenFriends,
            onShareStatsChange = viewModel::setShareStats,
            onOpenLeaderboard = onOpenLeaderboard,
            onOpenAdPrivacy = { activityContext.findActivity()?.let(viewModel::openAdPrivacyOptions) },
        ),
    )
}

/**
 * Zustandsloser Bildschirminhalt des Kontos: im [AccountUiState.SignedOut] die
 * Opt-in-Erklaerung mit Login-Button, im [AccountUiState.SignedIn] Konto,
 * Profil-Auswahl, Anzeigename, Abmelden und Konto loeschen (mit Bestaetigung).
 * Im [AccountUiState.Loading] bleibt die Flaeche leer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreenContent(
    uiState: AccountUiState,
    message: AccountMessage?,
    callbacks: AccountScreenCallbacks,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = callbacks.onBack)
    val snackbarHostState = remember { SnackbarHostState() }
    val messageText = message?.let { stringResource(it.textRes()) }
    LaunchedEffect(message) {
        if (messageText != null) {
            // finally: auch beim Verlassen quittieren (wie in den Einstellungen).
            try {
                snackbarHostState.showSnackbar(messageText)
            } finally {
                callbacks.onMessageShown()
            }
        }
    }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.account_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    TextButton(onClick = callbacks.onBack) {
                        Text(stringResource(R.string.game_back))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            when (uiState) {
                AccountUiState.Loading -> Unit
                is AccountUiState.SignedOut -> SignedOutContent(uiState, callbacks)
                is AccountUiState.SignedIn -> SignedInContent(
                    state = uiState,
                    callbacks = callbacks,
                    onDeleteClick = { confirmDelete = true },
                )
            }
        }
    }
    if (confirmDelete && uiState is AccountUiState.SignedIn) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.account_delete_title)) },
            text = { Text(stringResource(R.string.account_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        callbacks.onDeleteAccount()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.account_delete_confirm),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(R.string.account_delete_cancel))
                }
            },
        )
    }
}

@Composable
private fun SignedOutContent(state: AccountUiState.SignedOut, callbacks: AccountScreenCallbacks) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.account_signed_out_heading),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.account_signed_out_body),
            style = MaterialTheme.typography.bodyMedium,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = callbacks.onSignIn, enabled = !state.busy) {
                Text(stringResource(R.string.account_sign_in))
            }
            if (state.busy) BusyIndicator(Modifier.padding(start = 16.dp))
        }
    }
}

@Composable
private fun SignedInContent(
    state: AccountUiState.SignedIn,
    callbacks: AccountScreenCallbacks,
    onDeleteClick: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp),
    ) {
        item(key = "section-account") {
            SectionHeader(stringResource(R.string.account_section_signed_in))
        }
        item(key = "account") {
            ListItem(
                headlineContent = { Text(state.email ?: stringResource(R.string.account_google_account)) },
                supportingContent = { Text(stringResource(R.string.account_signed_in_with_google)) },
            )
        }
        item(key = "section-online") {
            SectionHeader(stringResource(R.string.account_section_online))
        }
        item(key = "friends") {
            ListItem(
                headlineContent = { Text(stringResource(R.string.account_friends)) },
                supportingContent = { Text(stringResource(R.string.account_friends_summary)) },
                modifier = Modifier.clickable(
                    enabled = !state.busy,
                    role = Role.Button,
                    onClick = callbacks.onOpenFriends,
                ),
            )
        }
        item(key = "leaderboard") {
            ListItem(
                headlineContent = { Text(stringResource(R.string.account_leaderboard)) },
                supportingContent = { Text(stringResource(R.string.account_leaderboard_summary)) },
                modifier = Modifier.clickable(
                    enabled = !state.busy,
                    role = Role.Button,
                    onClick = callbacks.onOpenLeaderboard,
                ),
            )
        }
        item(key = "ad-privacy") {
            ListItem(
                headlineContent = { Text(stringResource(R.string.account_ad_privacy)) },
                supportingContent = { Text(stringResource(R.string.account_ad_privacy_summary)) },
                modifier = Modifier.clickable(
                    enabled = !state.busy,
                    role = Role.Button,
                    onClick = callbacks.onOpenAdPrivacy,
                ),
            )
        }
        item(key = "share-stats") {
            // Ohne Profil laesst sich Teilen nur ausschalten, nicht einschalten.
            val enabled = !state.busy && (state.shareStats || state.displayName != null)
            ListItem(
                headlineContent = { Text(stringResource(R.string.account_share_stats)) },
                supportingContent = {
                    Text(
                        stringResource(
                            if (state.displayName == null && !state.shareStats) {
                                R.string.account_share_stats_needs_profile
                            } else {
                                R.string.account_share_stats_summary
                            },
                        ),
                    )
                },
                trailingContent = { Switch(checked = state.shareStats, onCheckedChange = null, enabled = enabled) },
                modifier = Modifier.toggleable(
                    value = state.shareStats,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = callbacks.onShareStatsChange,
                ),
            )
        }
        item(key = "section-profile") {
            SectionHeader(stringResource(R.string.account_section_profile))
        }
        item(key = "profile-hint") {
            BodyText(stringResource(R.string.account_profile_hint))
        }
        if (state.players.isEmpty()) {
            item(key = "no-players") { BodyText(stringResource(R.string.account_no_players)) }
        }
        items(state.players, key = { it.id }) { player ->
            val selected = player.id == state.linkedPlayerId
            ListItem(
                headlineContent = { Text(player.name) },
                leadingContent = { RadioButton(selected = selected, onClick = null) },
                modifier = Modifier.selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    onClick = { callbacks.onLinkPlayer(player.id) },
                ),
            )
        }
        item(key = "display-name") {
            BodyText(
                text = state.displayName?.let { stringResource(R.string.account_display_name, it) }
                    ?: stringResource(R.string.account_display_name_none),
            )
        }
        item(key = "actions") {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = callbacks.onSignOut, enabled = !state.busy) {
                        Text(stringResource(R.string.account_sign_out))
                    }
                    if (state.busy) BusyIndicator(Modifier.padding(start = 16.dp))
                }
                TextButton(onClick = onDeleteClick, enabled = !state.busy) {
                    Text(
                        text = stringResource(R.string.account_delete),
                        color = if (state.busy) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                    )
                }
            }
        }
    }
}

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
private fun BodyText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun BusyIndicator(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.account_busy_cd)
    CircularProgressIndicator(
        modifier = modifier
            .size(24.dp)
            .semantics { contentDescription = description },
    )
}

/** Text-Ressource je [AccountMessage]. */
@StringRes
internal fun AccountMessage.textRes(): Int = when (this) {
    AccountMessage.SIGN_IN_FAILED -> R.string.account_msg_sign_in_failed
    AccountMessage.NO_GOOGLE_ACCOUNT -> R.string.account_msg_no_google_account
    AccountMessage.NETWORK_ERROR -> R.string.account_msg_network
    AccountMessage.SIGN_OUT_FAILED -> R.string.account_msg_sign_out_failed
    AccountMessage.DELETE_FAILED -> R.string.account_msg_delete_failed
    AccountMessage.ACCOUNT_DELETED -> R.string.account_msg_deleted
    AccountMessage.LINK_FAILED -> R.string.account_msg_link_failed
    AccountMessage.SHARE_UPLOADED -> R.string.account_msg_share_uploaded
    AccountMessage.SHARE_PENDING -> R.string.account_msg_share_pending
    AccountMessage.SHARE_FAILED -> R.string.account_msg_share_failed
    AccountMessage.UNSHARE_FAILED -> R.string.account_msg_unshare_failed
    AccountMessage.AD_PRIVACY_NOT_REQUIRED -> R.string.account_msg_ad_privacy_not_required
    AccountMessage.AD_PRIVACY_FAILED -> R.string.account_msg_ad_privacy_failed
}

// --- Previews ---

private val previewPlayers = listOf(
    Player(id = 1, name = "Tom", createdAt = 0),
    Player(id = 2, name = "Anna", createdAt = 0),
)

@Preview(showBackground = true, name = "Abgemeldet")
@Composable
private fun AccountSignedOutPreview() {
    TomsDartsTheme {
        AccountScreenContent(
            uiState = AccountUiState.SignedOut(),
            message = null,
            callbacks = AccountScreenCallbacks(),
        )
    }
}

@Preview(showBackground = true, name = "Anmeldung laeuft")
@Composable
private fun AccountSigningInPreview() {
    TomsDartsTheme {
        AccountScreenContent(
            uiState = AccountUiState.SignedOut(busy = true),
            message = null,
            callbacks = AccountScreenCallbacks(),
        )
    }
}

@Preview(showBackground = true, name = "Angemeldet, Profil gewaehlt")
@Composable
private fun AccountSignedInPreview() {
    TomsDartsTheme {
        AccountScreenContent(
            uiState = AccountUiState.SignedIn(
                email = "tom@example.com",
                players = previewPlayers,
                linkedPlayerId = 1,
                displayName = "Tom",
                shareStats = true,
            ),
            message = null,
            callbacks = AccountScreenCallbacks(),
        )
    }
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Dunkel, ohne Spieler")
@Composable
private fun AccountSignedInNoPlayersPreview() {
    TomsDartsTheme {
        AccountScreenContent(
            uiState = AccountUiState.SignedIn(
                email = null,
                players = emptyList(),
                linkedPlayerId = null,
                displayName = null,
            ),
            message = null,
            callbacks = AccountScreenCallbacks(),
        )
    }
}
