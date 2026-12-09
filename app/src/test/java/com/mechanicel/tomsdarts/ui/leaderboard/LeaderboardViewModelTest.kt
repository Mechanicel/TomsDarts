package com.mechanicel.tomsdarts.ui.leaderboard

import com.mechanicel.tomsdarts.data.entity.Player
import com.mechanicel.tomsdarts.online.AccountLocalStore
import com.mechanicel.tomsdarts.online.AccountUser
import com.mechanicel.tomsdarts.online.FakeCloud
import com.mechanicel.tomsdarts.online.FakeLeaderboardStore
import com.mechanicel.tomsdarts.online.FakePlayerDao
import com.mechanicel.tomsdarts.online.FriendIds
import com.mechanicel.tomsdarts.online.InMemoryPreferencesDataStore
import com.mechanicel.tomsdarts.online.LeaderboardRepository
import com.mechanicel.tomsdarts.online.OnlineError
import com.mechanicel.tomsdarts.online.OnlineException
import com.mechanicel.tomsdarts.online.PlayerNameSource
import com.mechanicel.tomsdarts.online.X01LegsSource
import com.mechanicel.tomsdarts.online.testStats
import com.mechanicel.tomsdarts.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Tests fuer [LeaderboardViewModel] (ADR-0046) mit Fakes - kein Firebase. */
@OptIn(ExperimentalCoroutinesApi::class)
class LeaderboardViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val store = AccountLocalStore(InMemoryPreferencesDataStore())
    private val leaderboard = FakeLeaderboardStore()
    private val cloud = FakeCloud()
    private val playerDao = FakePlayerDao(listOf(Player(id = 1, name = "Tom", createdAt = 0)))
    private val repository = LeaderboardRepository(
        localStore = store,
        playerNames = PlayerNameSource { id -> playerDao.getById(id)?.name },
        legsSource = X01LegsSource { emptyList() },
        leaderboardStore = leaderboard,
        friendsStore = cloud,
    )

    private suspend fun signedIn(share: Boolean) {
        store.saveAccount(AccountUser("me", null))
        store.linkPlayer(1)
        if (share) store.setShareStats(true)
    }

    /** Neues ViewModel, Screen betreten, Laden abgeschlossen. */
    private fun TestScope.loaded(): LeaderboardViewModel {
        val viewModel = LeaderboardViewModel(store.account, repository)
        backgroundScope.launch { viewModel.shareStats.collect {} }
        viewModel.onScreenEntered()
        runCurrent()
        return viewModel
    }

    private fun LeaderboardViewModel.content() = uiState.value as LeaderboardUiState.Content

    @Test
    fun abgemeldetOhneCloudZugriff() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        val viewModel = loaded()
        assertEquals(LeaderboardUiState.SignedOut, viewModel.uiState.value)
        assertTrue(leaderboard.calls.isEmpty())
        assertTrue(cloud.calls.isEmpty())
    }

    @Test
    fun oeffnenMitTeilenLaedtErstHochDannGlobal() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedIn(share = true)
        leaderboard.docs["a"] = testStats("Anna", 70.0, 20)

        val viewModel = loaded()

        assertEquals("upsert:me", leaderboard.calls.first())
        assertTrue(leaderboard.calls[1].startsWith("top:"))
        // eigener Eintrag hat 0 Legs -> nicht in der globalen Liste
        assertEquals(listOf("a"), viewModel.content().rows.map { it.entry.uid })
        assertTrue(viewModel.shareStats.value)
    }

    @Test
    fun oeffnenOhneTeilenKeinUploadUndHinweis() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedIn(share = false)

        val viewModel = loaded()

        assertEquals(listOf("top:10:100"), leaderboard.calls)
        assertTrue(viewModel.content().rows.isEmpty())
        assertFalse(viewModel.shareStats.value)
    }

    @Test
    fun uploadFehlerBeimOeffnenIstStill() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedIn(share = true)
        leaderboard.upsertFailure = OnlineException(OnlineError.UNKNOWN)

        val viewModel = loaded()

        assertTrue(viewModel.uiState.value is LeaderboardUiState.Content)
        assertEquals(null, viewModel.message.value)
    }

    @Test
    fun erneutesBetretenNachTeilenEinschaltenLaedtHochUndNeu() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        // Bestenliste geoeffnet, dann im Konto „Statistik teilen" eingeschaltet.
        signedIn(share = false)
        val viewModel = loaded()
        assertEquals(listOf("top:10:100"), leaderboard.calls)
        store.setShareStats(true)
        leaderboard.docs["a"] = testStats("Anna", 70.0, 20)
        val gate = CompletableDeferred<Unit>().also { leaderboard.upsertGate = it }

        viewModel.onScreenEntered()
        runCurrent()
        assertTrue("Liste bleibt stehen", viewModel.content().busy)

        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf("top:10:100", "upsert:me", "top:10:100"), leaderboard.calls)
        assertEquals(listOf("a"), viewModel.content().rows.map { it.entry.uid })
        assertFalse(viewModel.content().busy)
        assertTrue(viewModel.shareStats.value)
    }

    @Test
    fun erneutesBetretenNachFehlerZeigtLadenUndLaedt() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedIn(share = true)
        leaderboard.failure = OnlineException(OnlineError.NETWORK)
        val viewModel = loaded()
        assertEquals(LeaderboardUiState.Error(offline = true), viewModel.uiState.value)

        leaderboard.failure = null
        val gate = CompletableDeferred<Unit>().also { leaderboard.upsertGate = it }
        viewModel.onScreenEntered()
        runCurrent()
        assertEquals(LeaderboardUiState.Loading, viewModel.uiState.value)

        gate.complete(Unit)
        runCurrent()
        assertTrue(viewModel.uiState.value is LeaderboardUiState.Content)
        assertEquals(listOf("upsert:me", "top:10:100", "upsert:me", "top:10:100"), leaderboard.calls)
    }

    @Test
    fun freundeTabZeigtFreundeUndNichtGewertete() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedIn(share = false)
        cloud.friendships += FriendIds.friendship("me", "anna")
        leaderboard.docs["anna"] = testStats("Anna", 60.0, 4)
        leaderboard.docs["me"] = testStats("Tom", 50.0, 15)

        val viewModel = loaded()
        viewModel.selectTab(LeaderboardTab.FRIENDS)
        runCurrent()

        assertEquals(LeaderboardTab.FRIENDS, viewModel.tab.value)
        val rows = viewModel.content().rows
        assertEquals(listOf("me", "anna"), rows.map { it.entry.uid })
        assertEquals(listOf(1, null), rows.map { it.rank })
        assertTrue(rows[0].isSelf)
    }

    @Test
    fun offlineFehlerUndRetry() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedIn(share = false)
        leaderboard.failure = OnlineException(OnlineError.NETWORK)

        val viewModel = loaded()
        assertEquals(LeaderboardUiState.Error(offline = true), viewModel.uiState.value)

        leaderboard.failure = null
        viewModel.refresh()
        runCurrent()
        assertTrue(viewModel.uiState.value is LeaderboardUiState.Content)
    }

    @Test
    fun sonstigerFehler() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedIn(share = false)
        leaderboard.failure = OnlineException(OnlineError.UNKNOWN)
        assertEquals(LeaderboardUiState.Error(offline = false), loaded().uiState.value)
    }

    @Test
    fun neuLadenOfflineBehaeltListeUndMeldet() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedIn(share = false)
        leaderboard.docs["a"] = testStats("Anna", 70.0, 20)
        val viewModel = loaded()

        leaderboard.failure = OnlineException(OnlineError.NETWORK)
        viewModel.refresh()
        runCurrent()

        assertEquals(1, viewModel.content().rows.size)
        assertFalse(viewModel.content().busy)
        assertEquals(LeaderboardMessage.NETWORK_ERROR, viewModel.message.value)
    }

    @Test
    fun teilenEinschaltenLaedtHochUndNeu() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedIn(share = false)
        val viewModel = loaded()

        viewModel.enableSharing()
        runCurrent()

        assertTrue(store.account.first()!!.shareStats)
        assertTrue(viewModel.shareStats.value)
        assertEquals(LeaderboardMessage.SHARED, viewModel.message.value)
        assertEquals(listOf("top:10:100", "upsert:me", "top:10:100"), leaderboard.calls)
    }

    @Test
    fun teilenEinschaltenOhneProfil() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        store.saveAccount(AccountUser("me", null))
        val viewModel = loaded()

        viewModel.enableSharing()
        runCurrent()

        assertEquals(LeaderboardMessage.NEEDS_PROFILE, viewModel.message.value)
        assertFalse(viewModel.shareStats.value)
    }

    @Test
    fun teilenEinschaltenOffline() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedIn(share = false)
        val viewModel = loaded()
        leaderboard.failure = OnlineException(OnlineError.NETWORK)

        viewModel.enableSharing()
        runCurrent()

        assertTrue("bleibt an, Upload folgt", viewModel.shareStats.value)
        assertFalse(viewModel.content().busy)
        assertEquals(LeaderboardMessage.SHARE_PENDING, viewModel.message.value)
        assertEquals("kein Neuladen offline", listOf("top:10:100", "upsert:me"), leaderboard.calls)
    }
}
