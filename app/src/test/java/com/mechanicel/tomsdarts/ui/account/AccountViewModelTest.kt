package com.mechanicel.tomsdarts.ui.account

import android.app.Activity
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.mechanicel.tomsdarts.data.entity.Player
import com.mechanicel.tomsdarts.data.repository.PlayerRepository
import com.mechanicel.tomsdarts.online.AccountLocalStore
import com.mechanicel.tomsdarts.online.AccountRepository
import com.mechanicel.tomsdarts.online.AccountUser
import com.mechanicel.tomsdarts.online.FakeAdsGateway
import com.mechanicel.tomsdarts.online.FakeAuthGateway
import com.mechanicel.tomsdarts.online.FakeCloud
import com.mechanicel.tomsdarts.online.FakeLeaderboardStore
import com.mechanicel.tomsdarts.online.FakePlayerDao
import com.mechanicel.tomsdarts.online.FakeTokenSource
import com.mechanicel.tomsdarts.online.GoogleIdTokenResult
import com.mechanicel.tomsdarts.online.InMemoryPreferencesDataStore
import com.mechanicel.tomsdarts.online.LeaderboardRepository
import com.mechanicel.tomsdarts.online.LocalAccount
import com.mechanicel.tomsdarts.online.OnlineAds
import com.mechanicel.tomsdarts.online.OnlineError
import com.mechanicel.tomsdarts.online.OnlineException
import com.mechanicel.tomsdarts.online.PlayerNameSource
import com.mechanicel.tomsdarts.online.X01LegsSource
import com.mechanicel.tomsdarts.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests fuer [AccountViewModel] (ADR-0044) mit Fakes (kein Firebase, kein
 * Credential Manager). Robolectric nur fuer den Context-Parameter.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccountViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val gateway = FakeAuthGateway()
    private val tokenSource = FakeTokenSource()
    private val store = AccountLocalStore(InMemoryPreferencesDataStore())
    private val repository = AccountRepository(store, gateway)
    private val playerDao = FakePlayerDao(
        listOf(Player(id = 1, name = "Tom", createdAt = 0), Player(id = 2, name = "Anna", createdAt = 0)),
    )

    private val leaderboardStore = FakeLeaderboardStore()
    private val leaderboard = LeaderboardRepository(
        localStore = store,
        playerNames = PlayerNameSource { id -> playerDao.getById(id)?.name },
        legsSource = X01LegsSource { emptyList() },
        leaderboardStore = leaderboardStore,
        friendsStore = FakeCloud(),
    )

    private fun newViewModel() =
        AccountViewModel(repository, PlayerRepository(playerDao), tokenSource, leaderboard)

    private fun TestScope.collect(viewModel: AccountViewModel) {
        backgroundScope.launch { viewModel.uiState.collect {} }
        runCurrent()
    }

    @Test
    fun startetAbgemeldetOhneFirebaseZuBeruehren() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        val viewModel = newViewModel()
        assertEquals(AccountUiState.Loading, viewModel.uiState.value)

        collect(viewModel)

        assertEquals(AccountUiState.SignedOut(), viewModel.uiState.value)
        assertTrue("Offline: kein Firebase-Zugriff", gateway.calls.isEmpty())
        assertEquals(0, tokenSource.requests)
    }

    @Test
    fun loginFuehrtZuAngemeldet() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.signIn(context)
        runCurrent()

        val state = viewModel.uiState.value as AccountUiState.SignedIn
        assertEquals("tom@example.com", state.email)
        assertEquals(listOf("Anna", "Tom"), state.players.map { it.name })
        assertNull(state.linkedPlayerId)
        assertNull(state.displayName)
        assertEquals(listOf("signIn:token"), gateway.calls)
        assertNull(viewModel.message.value)
    }

    @Test
    fun abbruchDerKontoauswahlIstStill() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        tokenSource.result = GoogleIdTokenResult.Cancelled
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.signIn(context)
        runCurrent()

        assertEquals(AccountUiState.SignedOut(), viewModel.uiState.value)
        assertNull(viewModel.message.value)
        assertTrue(gateway.calls.isEmpty())
    }

    @Test
    fun keinGoogleKontoMeldetHinweis() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        tokenSource.result = GoogleIdTokenResult.NoCredential
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.signIn(context)
        runCurrent()

        assertEquals(AccountMessage.NO_GOOGLE_ACCOUNT, viewModel.message.value)
        viewModel.onMessageShown()
        assertNull(viewModel.message.value)
    }

    @Test
    fun tokenFehlerMeldetLoginFehler() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        tokenSource.result = GoogleIdTokenResult.Failure
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.signIn(context)
        runCurrent()

        assertEquals(AccountMessage.SIGN_IN_FAILED, viewModel.message.value)
        assertEquals(AccountUiState.SignedOut(), viewModel.uiState.value)
    }

    @Test
    fun netzwerkfehlerBeimLoginMeldetVerbindung() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        gateway.failure = OnlineException(OnlineError.NETWORK)
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.signIn(context)
        runCurrent()

        assertEquals(AccountMessage.NETWORK_ERROR, viewModel.message.value)
        assertEquals(AccountUiState.SignedOut(busy = false), viewModel.uiState.value)
    }

    @Test
    fun sonstigerFirebaseFehlerMeldetLoginFehler() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        gateway.failure = OnlineException(OnlineError.UNKNOWN)
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.signIn(context)
        runCurrent()

        assertEquals(AccountMessage.SIGN_IN_FAILED, viewModel.message.value)
    }

    @Test
    fun profilVerknuepfenSetztAnzeigename() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        val viewModel = newViewModel()
        collect(viewModel)
        viewModel.signIn(context)
        runCurrent()

        viewModel.linkPlayer(2)
        runCurrent()

        val state = viewModel.uiState.value as AccountUiState.SignedIn
        assertEquals(2L, state.linkedPlayerId)
        assertEquals("Anna", state.displayName)
    }

    @Test
    fun umbenennenDesSpielersAendertAnzeigename() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        val viewModel = newViewModel()
        collect(viewModel)
        viewModel.signIn(context)
        viewModel.linkPlayer(1)
        runCurrent()

        playerDao.update(Player(id = 1, name = "Tommi", createdAt = 0))
        runCurrent()

        assertEquals("Tommi", (viewModel.uiState.value as AccountUiState.SignedIn).displayName)
    }

    @Test
    fun geloeschterVerknuepfterSpielerGiltAlsNichtGewaehlt() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        val viewModel = newViewModel()
        collect(viewModel)
        viewModel.signIn(context)
        viewModel.linkPlayer(1)
        runCurrent()

        playerDao.delete(Player(id = 1, name = "Tom", createdAt = 0))
        runCurrent()

        val state = viewModel.uiState.value as AccountUiState.SignedIn
        assertNull(state.linkedPlayerId)
        assertNull(state.displayName)
    }

    @Test
    fun logoutFuehrtZuAbgemeldetUndVergisstCredential() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        val viewModel = newViewModel()
        collect(viewModel)
        viewModel.signIn(context)
        runCurrent()

        viewModel.signOut()
        runCurrent()

        assertEquals(AccountUiState.SignedOut(), viewModel.uiState.value)
        assertEquals(1, tokenSource.clears)
    }

    @Test
    fun logoutFehlerBleibtAngemeldet() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        val viewModel = newViewModel()
        collect(viewModel)
        viewModel.signIn(context)
        runCurrent()
        gateway.failure = OnlineException(OnlineError.UNKNOWN)

        viewModel.signOut()
        runCurrent()

        assertTrue(viewModel.uiState.value is AccountUiState.SignedIn)
        assertEquals(AccountMessage.SIGN_OUT_FAILED, viewModel.message.value)
        assertEquals(0, tokenSource.clears)
    }

    @Test
    fun kontoLoeschenFordertFrischesTokenAn() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        val viewModel = newViewModel()
        collect(viewModel)
        viewModel.signIn(context)
        runCurrent()
        tokenSource.result = GoogleIdTokenResult.Success("frisch")

        viewModel.deleteAccount(context)
        runCurrent()

        assertEquals(2, tokenSource.requests)
        assertEquals(listOf("reauth:frisch", "delete"), gateway.calls.takeLast(2))
        assertEquals(AccountUiState.SignedOut(), viewModel.uiState.value)
        assertEquals(AccountMessage.ACCOUNT_DELETED, viewModel.message.value)
    }

    @Test
    fun kontoLoeschenAbgebrochenBleibtAngemeldet() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        val viewModel = newViewModel()
        collect(viewModel)
        viewModel.signIn(context)
        runCurrent()
        tokenSource.result = GoogleIdTokenResult.Cancelled

        viewModel.deleteAccount(context)
        runCurrent()

        assertTrue(viewModel.uiState.value is AccountUiState.SignedIn)
        assertTrue(gateway.calls.none { it == "delete" })
        assertNull(viewModel.message.value)
    }

    @Test
    fun kontoLoeschenFehlerMeldetFehler() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        val viewModel = newViewModel()
        collect(viewModel)
        viewModel.signIn(context)
        runCurrent()
        gateway.failure = OnlineException(OnlineError.ACCOUNT_INVALID)

        viewModel.deleteAccount(context)
        runCurrent()

        assertTrue(viewModel.uiState.value is AccountUiState.SignedIn)
        assertEquals(AccountMessage.DELETE_FAILED, viewModel.message.value)
    }

    @Test
    fun bestehendesKontoOhneFirebaseSitzungWirdBeimStartBereinigt() =
        runTest(mainDispatcherRule.testDispatcher.scheduler) {
            store.saveAccount(AccountUser("uid-1", null))
            gateway.user = null

            val viewModel = newViewModel()
            collect(viewModel)

            assertEquals(listOf("currentUser"), gateway.calls)
            assertEquals(AccountUiState.SignedOut(), viewModel.uiState.value)
        }

    @Test
    fun bestehendesKontoMitSitzungBleibtAngemeldet() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        store.saveAccount(AccountUser("uid-1", "tom@example.com"))
        gateway.user = AccountUser("uid-1", "tom@example.com")

        val viewModel = newViewModel()
        collect(viewModel)

        assertTrue(viewModel.uiState.value is AccountUiState.SignedIn)
    }

    @Test
    fun toUiStateOhneKontoIstAbgemeldet() {
        assertEquals(AccountUiState.SignedOut(busy = true), toUiState(null, emptyList(), busy = true))
    }

    @Test
    fun toUiStateMitKontoUndSpieler() {
        val players = listOf(Player(id = 4, name = "Kim", createdAt = 0))

        assertEquals(
            AccountUiState.SignedIn(
                email = null,
                players = players,
                linkedPlayerId = 4,
                displayName = "Kim",
                busy = false,
            ),
            toUiState(LocalAccount("u", null, 4), players, busy = false),
        )
    }

    @Test
    fun cloudProfilFolgtLoginProfilwahlUndUmbenennung() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        val cloud = FakeCloud()
        val viewModel = AccountViewModel(
            AccountRepository(store, gateway, cloudProfileStore = cloud),
            PlayerRepository(playerDao),
            tokenSource,
            leaderboard,
        )
        collect(viewModel)
        assertTrue("ohne Konto keine Cloud-Zugriffe", cloud.calls.isEmpty())

        viewModel.signIn(context)
        runCurrent()
        assertTrue("ohne Profil kein Cloud-Profil", cloud.calls.isEmpty())

        viewModel.linkPlayer(1)
        runCurrent()
        playerDao.update(Player(id = 1, name = "Tommi", createdAt = 0))
        runCurrent()
        viewModel.linkPlayer(2)
        runCurrent()

        assertEquals(listOf("upsert:uid-1:Tom", "upsert:uid-1:Tommi", "upsert:uid-1:Anna"), cloud.calls)
    }

    @Test
    fun cloudProfilFehlerIstStill() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        val cloud = FakeCloud().apply { failure = OnlineException(OnlineError.NETWORK) }
        val viewModel = AccountViewModel(
            AccountRepository(store, gateway, cloudProfileStore = cloud),
            PlayerRepository(playerDao),
            tokenSource,
            leaderboard,
        )
        collect(viewModel)
        viewModel.signIn(context)
        viewModel.linkPlayer(1)
        runCurrent()

        assertEquals(listOf("upsert:uid-1:Tom"), cloud.calls)
        assertNull(viewModel.message.value)
        assertTrue(viewModel.uiState.value is AccountUiState.SignedIn)
    }

    @Test
    fun statistikTeilenEinschaltenLaedtHochUndAusschaltenLoescht() =
        runTest(mainDispatcherRule.testDispatcher.scheduler) {
            gateway.user = AccountUser("me", null)
            store.saveAccount(AccountUser("me", null))
            store.linkPlayer(1)
            val viewModel = newViewModel()
            collect(viewModel)
            assertEquals(false, (viewModel.uiState.value as AccountUiState.SignedIn).shareStats)

            viewModel.setShareStats(true)
            runCurrent()
            assertEquals(true, (viewModel.uiState.value as AccountUiState.SignedIn).shareStats)
            assertEquals(AccountMessage.SHARE_UPLOADED, viewModel.message.value)
            assertEquals("Tom", leaderboardStore.docs.getValue("me").displayName)

            viewModel.setShareStats(false)
            runCurrent()
            assertEquals(false, (viewModel.uiState.value as AccountUiState.SignedIn).shareStats)
            assertTrue(leaderboardStore.docs.isEmpty())
            assertEquals(listOf("upsert:me", "delete:me"), leaderboardStore.calls)
        }

    @Test
    fun statistikTeilenOfflineBleibtAnMitHinweis() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        gateway.user = AccountUser("me", null)
        store.saveAccount(AccountUser("me", null))
        store.linkPlayer(1)
        leaderboardStore.failure = OnlineException(OnlineError.NETWORK)
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.setShareStats(true)
        runCurrent()
        assertEquals(true, (viewModel.uiState.value as AccountUiState.SignedIn).shareStats)
        assertEquals(AccountMessage.SHARE_PENDING, viewModel.message.value)

        viewModel.onMessageShown()
        viewModel.setShareStats(false)
        runCurrent()
        assertEquals("Loeschen gescheitert: bleibt an", true, (viewModel.uiState.value as AccountUiState.SignedIn).shareStats)
        assertEquals(AccountMessage.NETWORK_ERROR, viewModel.message.value)
    }

    @Test
    fun statistikTeilenSonstigerFehler() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        gateway.user = AccountUser("me", null)
        store.saveAccount(AccountUser("me", null))
        store.linkPlayer(1)
        leaderboardStore.failure = OnlineException(OnlineError.UNKNOWN)
        val viewModel = newViewModel()
        collect(viewModel)

        viewModel.setShareStats(true)
        runCurrent()
        assertEquals(AccountMessage.SHARE_FAILED, viewModel.message.value)
        viewModel.onMessageShown()
        viewModel.setShareStats(false)
        runCurrent()
        assertEquals(AccountMessage.UNSHARE_FAILED, viewModel.message.value)
    }

    @Test
    fun werbeDatenschutzOptionenMeldenErgebnis() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        gateway.user = AccountUser("me", null)
        store.saveAccount(AccountUser("me", null))
        val ads = FakeAdsGateway()
        val viewModel = AccountViewModel(
            repository,
            PlayerRepository(playerDao),
            tokenSource,
            leaderboard,
            OnlineAds(isSignedIn = { store.account.first() != null }, gatewayProvider = { ads }),
        )
        val activity = Robolectric.buildActivity(Activity::class.java).get()

        viewModel.openAdPrivacyOptions(activity)
        runCurrent()
        assertTrue("showPrivacyOptionsForm" in ads.calls)
        assertNull(viewModel.message.value)

        ads.privacyOptionsRequired = false
        viewModel.openAdPrivacyOptions(activity)
        runCurrent()
        assertEquals(AccountMessage.AD_PRIVACY_NOT_REQUIRED, viewModel.message.value)

        viewModel.onMessageShown()
        ads.privacyOptionsRequired = true
        ads.privacyFormFailure = IllegalStateException("offline")
        viewModel.openAdPrivacyOptions(activity)
        runCurrent()
        assertEquals(AccountMessage.AD_PRIVACY_FAILED, viewModel.message.value)
        assertTrue("Datenschutz-Optionen initialisieren kein SDK", "initializeSdk" !in ads.calls)
    }

    @Test
    fun werbeDatenschutzOptionenVerlorenerCallbackGibtNachTimeoutFrei() =
        runTest(mainDispatcherRule.testDispatcher.scheduler) {
            gateway.user = AccountUser("me", null)
            store.saveAccount(AccountUser("me", null))
            val ads = FakeAdsGateway().apply { privacyFormHangs = true }
            val viewModel = AccountViewModel(
                repository,
                PlayerRepository(playerDao),
                tokenSource,
                leaderboard,
                OnlineAds(isSignedIn = { store.account.first() != null }, gatewayProvider = { ads }),
            )
            collect(viewModel)
            val activity = Robolectric.buildActivity(Activity::class.java).get()

            viewModel.openAdPrivacyOptions(activity)
            runCurrent()
            assertTrue((viewModel.uiState.value as AccountUiState.SignedIn).busy)

            advanceTimeBy(AccountViewModel.AD_PRIVACY_TIMEOUT_MS + 1)
            runCurrent()
            assertEquals(false, (viewModel.uiState.value as AccountUiState.SignedIn).busy)
            assertNull("Timeout ist still", viewModel.message.value)

            // Danach ist die Aktion wieder moeglich.
            ads.privacyFormHangs = false
            ads.privacyOptionsRequired = false
            viewModel.openAdPrivacyOptions(activity)
            runCurrent()
            assertEquals(AccountMessage.AD_PRIVACY_NOT_REQUIRED, viewModel.message.value)
        }

    @Test
    fun werbeDatenschutzOptionenAbgemeldetOhneUmp() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        var gatewayCreated = false
        val viewModel = AccountViewModel(
            repository,
            PlayerRepository(playerDao),
            tokenSource,
            leaderboard,
            OnlineAds(isSignedIn = { store.account.first() != null }, gatewayProvider = {
                gatewayCreated = true
                FakeAdsGateway()
            }),
        )
        viewModel.openAdPrivacyOptions(Robolectric.buildActivity(Activity::class.java).get())
        runCurrent()

        assertTrue("abgemeldet kein UMP", !gatewayCreated)
        assertNull(viewModel.message.value)
    }
}
