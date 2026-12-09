package com.mechanicel.tomsdarts.ui.leaderboard

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mechanicel.tomsdarts.R
import com.mechanicel.tomsdarts.online.AdPlacement
import com.mechanicel.tomsdarts.ui.ads.OnlineAdBanner
import com.mechanicel.tomsdarts.online.LEADERBOARD_MIN_LEGS
import com.mechanicel.tomsdarts.online.LeaderboardEntry
import com.mechanicel.tomsdarts.online.LeaderboardRow
import com.mechanicel.tomsdarts.online.LeaderboardStats
import com.mechanicel.tomsdarts.ui.stats.formatAverage
import com.mechanicel.tomsdarts.ui.stats.formatCount
import com.mechanicel.tomsdarts.ui.stats.formatPercent
import com.mechanicel.tomsdarts.ui.theme.TomsDartsTheme

private val RANK_WIDTH = 40.dp
private val AVERAGE_WIDTH = 64.dp
private val LEGS_WIDTH = 48.dp
private val CHECKOUT_WIDTH = 72.dp

/**
 * Callbacks des Leaderboards fuer die zustandslose [LeaderboardScreenContent].
 *
 * @param onBack Zurueck zum Konto (TopAppBar, System-Zurueck, „Zum Konto").
 * @param onEnableSharing „Statistik teilen" einschalten (Hinweis-Button).
 */
data class LeaderboardScreenCallbacks(
    val onBack: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onSelectTab: (LeaderboardTab) -> Unit = {},
    val onEnableSharing: () -> Unit = {},
    val onMessageShown: () -> Unit = {},
)

/** Einstiegspunkt des Leaderboards (ADR-0046, nur angemeldet ueber den Konto-Screen). */
@Composable
fun LeaderboardScreen(
    onBack: () -> Unit,
    viewModel: LeaderboardViewModel = viewModel(factory = LeaderboardViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val tab by viewModel.tab.collectAsStateWithLifecycle()
    val shareStats by viewModel.shareStats.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    // ViewModel ist Activity-weit: bei jedem Betreten neu laden (nicht nur beim ersten).
    LaunchedEffect(viewModel) { viewModel.onScreenEntered() }
    LeaderboardScreenContent(
        uiState = uiState,
        tab = tab,
        shareStats = shareStats,
        message = message,
        callbacks = LeaderboardScreenCallbacks(
            onBack = onBack,
            onRefresh = viewModel::refresh,
            onSelectTab = viewModel::selectTab,
            onEnableSharing = viewModel::enableSharing,
            onMessageShown = viewModel::onMessageShown,
        ),
        adBanner = { OnlineAdBanner(AdPlacement.LEADERBOARD) },
    )
}

/**
 * Zustandsloser Bildschirminhalt des Leaderboards: Umschalter „Alle"/„Freunde",
 * Laden, Fehler mit „Erneut versuchen", Hinweis „Statistik teilen ist aus" und
 * die Rangliste (eigene Zeile hervorgehoben, nicht gewertete ausgegraut).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaderboardScreenContent(
    uiState: LeaderboardUiState,
    tab: LeaderboardTab,
    shareStats: Boolean,
    message: LeaderboardMessage?,
    callbacks: LeaderboardScreenCallbacks,
    modifier: Modifier = Modifier,
    adBanner: @Composable () -> Unit = {},
) {
    BackHandler(onBack = callbacks.onBack)
    val snackbarHostState = remember { SnackbarHostState() }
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
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.leaderboard_title),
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
                    if (uiState is LeaderboardUiState.Content) {
                        TextButton(onClick = callbacks.onRefresh, enabled = !uiState.busy) {
                            Text(stringResource(R.string.leaderboard_refresh))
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
            ) {
                if (uiState != LeaderboardUiState.SignedOut) {
                    TabSwitch(tab = tab, onSelect = callbacks.onSelectTab)
                }
                when (uiState) {
                    LeaderboardUiState.Loading -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) { BusyIndicator(Modifier.size(48.dp)) }
                    LeaderboardUiState.SignedOut -> HintContent(
                        text = stringResource(R.string.leaderboard_signed_out),
                        buttonText = stringResource(R.string.leaderboard_to_account),
                        onClick = callbacks.onBack,
                    )
                    is LeaderboardUiState.Error -> HintContent(
                        text = stringResource(
                            if (uiState.offline) R.string.leaderboard_error_offline else R.string.leaderboard_error_generic,
                        ),
                        buttonText = stringResource(R.string.leaderboard_retry),
                        onClick = callbacks.onRefresh,
                    )
                    is LeaderboardUiState.Content -> LoadedContent(
                        state = uiState,
                        tab = tab,
                        shareStats = shareStats,
                        onEnableSharing = callbacks.onEnableSharing,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TabSwitch(tab: LeaderboardTab, onSelect: (LeaderboardTab) -> Unit) {
    val tabs = LeaderboardTab.entries
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        tabs.forEachIndexed { index, item ->
            SegmentedButton(
                selected = item == tab,
                onClick = { onSelect(item) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = tabs.size),
                label = {
                    Text(
                        stringResource(
                            when (item) {
                                LeaderboardTab.ALL -> R.string.leaderboard_tab_all
                                LeaderboardTab.FRIENDS -> R.string.leaderboard_tab_friends
                            },
                        ),
                    )
                },
            )
        }
    }
}

@Composable
private fun HintContent(text: String, buttonText: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onClick) { Text(buttonText) }
    }
}

@Composable
private fun LoadedContent(
    state: LeaderboardUiState.Content,
    tab: LeaderboardTab,
    shareStats: Boolean,
    onEnableSharing: () -> Unit,
) {
    val ranked = state.rows.filter { it.rank != null }
    val unranked = state.rows.filter { it.rank == null }
    LazyColumn(modifier = Modifier.fillMaxWidth()) {
        if (!shareStats) {
            item(key = "share-off") {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.leaderboard_share_off),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Button(onClick = onEnableSharing, enabled = !state.busy) {
                            Text(stringResource(R.string.leaderboard_enable_sharing))
                        }
                    }
                }
            }
        }
        item(key = "info") {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.leaderboard_rule, LEADERBOARD_MIN_LEGS),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (state.busy) BusyIndicator(Modifier.padding(start = 16.dp).size(24.dp))
            }
        }
        if (state.rows.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = stringResource(
                        when (tab) {
                            LeaderboardTab.ALL -> R.string.leaderboard_empty_all
                            LeaderboardTab.FRIENDS -> R.string.leaderboard_empty_friends
                        },
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(16.dp),
                )
            }
            return@LazyColumn
        }
        item(key = "header") { HeaderRow() }
        items(ranked, key = { "ranked-${it.entry.uid}" }) { row -> EntryRow(row) }
        if (unranked.isNotEmpty()) {
            item(key = "unranked-header") {
                Text(
                    text = stringResource(R.string.leaderboard_unranked, LEADERBOARD_MIN_LEGS),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)
                        .semantics { heading() },
                )
            }
            items(unranked, key = { "unranked-${it.entry.uid}" }) { row -> EntryRow(row) }
        }
    }
}

@Composable
private fun HeaderRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clearAndSetSemantics { },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val style = MaterialTheme.typography.labelMedium
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Text(stringResource(R.string.leaderboard_col_rank), style = style, color = color, modifier = Modifier.width(RANK_WIDTH))
        Text(stringResource(R.string.leaderboard_col_name), style = style, color = color, modifier = Modifier.weight(1f))
        NumberCell(stringResource(R.string.leaderboard_col_average), AVERAGE_WIDTH, style, color)
        NumberCell(stringResource(R.string.leaderboard_col_legs), LEGS_WIDTH, style, color)
        NumberCell(stringResource(R.string.leaderboard_col_checkout), CHECKOUT_WIDTH, style, color)
    }
}

@Composable
private fun EntryRow(row: LeaderboardRow) {
    val stats = row.entry.stats
    val none = stringResource(R.string.stats_value_none)
    val average = formatAverage(stats.threeDartAverage) ?: none
    val checkout = formatPercent(stats.checkoutRate) ?: none
    val legs = formatCount(stats.x01Legs)
    val name = if (row.isSelf) stringResource(R.string.leaderboard_self, stats.displayName) else stats.displayName
    val description = if (row.rank != null) {
        stringResource(R.string.leaderboard_row_cd, row.rank, name, average, legs, checkout)
    } else {
        stringResource(R.string.leaderboard_row_unranked_cd, name, average, legs, checkout)
    }
    val color = when {
        row.rank == null -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
        row.isSelf -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val background = if (row.isSelf) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val style = MaterialTheme.typography.bodyLarge
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(background)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = row.rank?.toString() ?: none,
            style = style,
            color = color,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(RANK_WIDTH),
        )
        Text(
            text = name,
            style = style,
            color = color,
            fontWeight = if (row.isSelf) FontWeight.Bold else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        NumberCell(average, AVERAGE_WIDTH, style, color, FontWeight.Bold)
        NumberCell(legs, LEGS_WIDTH, style, color)
        NumberCell(checkout, CHECKOUT_WIDTH, style, color)
    }
}

@Composable
private fun NumberCell(
    text: String,
    width: Dp,
    style: TextStyle,
    color: Color,
    fontWeight: FontWeight? = null,
) {
    Text(
        text = text,
        style = style,
        color = color,
        fontWeight = fontWeight,
        textAlign = TextAlign.End,
        maxLines = 1,
        modifier = Modifier.width(width),
    )
}

@Composable
private fun BusyIndicator(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.leaderboard_busy_cd)
    CircularProgressIndicator(modifier = modifier.semantics { contentDescription = description })
}

/** Text-Ressource je [LeaderboardMessage]. */
@StringRes
internal fun LeaderboardMessage.textRes(): Int = when (this) {
    LeaderboardMessage.SHARED -> R.string.leaderboard_msg_shared
    LeaderboardMessage.SHARE_PENDING -> R.string.leaderboard_msg_share_pending
    LeaderboardMessage.SHARE_FAILED -> R.string.leaderboard_msg_share_failed
    LeaderboardMessage.NEEDS_PROFILE -> R.string.leaderboard_msg_needs_profile
    LeaderboardMessage.NETWORK_ERROR -> R.string.leaderboard_msg_network
    LeaderboardMessage.LOAD_FAILED -> R.string.leaderboard_msg_failed
}

// --- Previews ---

private fun previewRow(rank: Int?, uid: String, name: String, avg: Double, legs: Int, co: Double?, self: Boolean = false) =
    LeaderboardRow(rank, LeaderboardEntry(uid, LeaderboardStats(name, avg, legs, co, null)), self)

private val previewRows = listOf(
    previewRow(1, "a", "Anna", 78.42, 120, 0.41),
    previewRow(2, "me", "Tom", 61.05, 34, 0.287, self = true),
    previewRow(3, "b", "Ben mit einem sehr langen Namen", 55.0, 12, null),
    previewRow(null, "c", "Carla", 70.0, 4, 0.5),
)

@Preview(showBackground = true, name = "Freunde, geteilt")
@Composable
private fun LeaderboardPreview() {
    TomsDartsTheme {
        LeaderboardScreenContent(
            uiState = LeaderboardUiState.Content(previewRows),
            tab = LeaderboardTab.FRIENDS,
            shareStats = true,
            message = null,
            callbacks = LeaderboardScreenCallbacks(),
        )
    }
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Dunkel, Teilen aus, leer")
@Composable
private fun LeaderboardShareOffPreview() {
    TomsDartsTheme {
        LeaderboardScreenContent(
            uiState = LeaderboardUiState.Content(emptyList()),
            tab = LeaderboardTab.ALL,
            shareStats = false,
            message = null,
            callbacks = LeaderboardScreenCallbacks(),
        )
    }
}

@Preview(showBackground = true, name = "Offline")
@Composable
private fun LeaderboardOfflinePreview() {
    TomsDartsTheme {
        LeaderboardScreenContent(
            uiState = LeaderboardUiState.Error(offline = true),
            tab = LeaderboardTab.ALL,
            shareStats = true,
            message = null,
            callbacks = LeaderboardScreenCallbacks(),
        )
    }
}
