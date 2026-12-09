package com.mechanicel.tomsdarts.ui.friends

import com.mechanicel.tomsdarts.data.entity.Player
import com.mechanicel.tomsdarts.data.repository.PlayerRepository
import com.mechanicel.tomsdarts.online.AccountLocalStore
import com.mechanicel.tomsdarts.online.AccountRepository
import com.mechanicel.tomsdarts.online.AccountUser
import com.mechanicel.tomsdarts.online.FakeAuthGateway
import com.mechanicel.tomsdarts.online.FakeCloud
import com.mechanicel.tomsdarts.online.FakePlayerDao
import com.mechanicel.tomsdarts.online.FriendEntry
import com.mechanicel.tomsdarts.online.FriendIds
import com.mechanicel.tomsdarts.online.FriendsRepository
import com.mechanicel.tomsdarts.online.InMemoryPreferencesDataStore
import com.mechanicel.tomsdarts.online.OnlineError
import com.mechanicel.tomsdarts.online.OnlineException
import com.mechanicel.tomsdarts.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Tests fuer [FriendsViewModel] (ADR-0045) mit [FakeCloud] - kein Firebase. */
@OptIn(ExperimentalCoroutinesApi::class)
class FriendsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val cloud = FakeCloud()
    private val gateway = FakeAuthGateway()
    private val store = AccountLocalStore(InMemoryPreferencesDataStore())
    private val playerDao = FakePlayerDao(listOf(Player(id = 1, name = "Tom", createdAt = 0)))

    private fun newViewModel() = FriendsViewModel(
        accountRepository = AccountRepository(store, gateway),
        playerRepository = PlayerRepository(playerDao),
        friendsRepository = FriendsRepository(cloud, cloud),
    )

    private suspend fun signedInWithProfile() {
        store.saveAccount(AccountUser("me", "tom@example.com"))
        store.linkPlayer(1)
    }

    /** Neues ViewModel, Screen betreten, Laden abgeschlossen. */
    private fun TestScope.loaded(): FriendsViewModel {
        val viewModel = newViewModel()
        viewModel.onScreenEntered()
        runCurrent()
        return viewModel
    }

    private fun FriendsViewModel.content() = uiState.value as FriendsUiState.Content

    @Test
    fun ohneKontoAbgemeldetUndKeinCloudZugriff() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        val viewModel = loaded()

        assertEquals(FriendsUiState.SignedOut, viewModel.uiState.value)
        assertTrue(cloud.calls.isEmpty())
        assertTrue(gateway.calls.isEmpty())
    }

    @Test
    fun ohneProfilHinweisUndKeinCloudZugriff() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        store.saveAccount(AccountUser("me", null))

        val viewModel = loaded()

        assertEquals(FriendsUiState.NeedsProfile, viewModel.uiState.value)
        assertTrue(cloud.calls.isEmpty())
    }

    @Test
    fun ohneBetretenKeinLaden() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedInWithProfile()

        val viewModel = newViewModel()
        runCurrent()

        assertEquals(FriendsUiState.Loading, viewModel.uiState.value)
        assertTrue(cloud.calls.isEmpty())
    }

    @Test
    fun erneutesBetretenNachProfilwahlZeigtFreunde() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        // Freunde vor „Mein Profil" geoeffnet (Activity-weites ViewModel bleibt bestehen).
        store.saveAccount(AccountUser("me", null))
        val viewModel = loaded()
        assertEquals(FriendsUiState.NeedsProfile, viewModel.uiState.value)

        store.linkPlayer(1)
        val gate = CompletableDeferred<Unit>().also { cloud.upsertGate = it }
        viewModel.onScreenEntered()
        runCurrent()
        assertEquals(FriendsUiState.Loading, viewModel.uiState.value)

        gate.complete(Unit)
        runCurrent()
        assertEquals("Tom", cloud.profiles.getValue("me").displayName)
        assertTrue(viewModel.uiState.value is FriendsUiState.Content)
    }

    @Test
    fun erneutesBetretenMitStandAktualisiertAnOrt() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedInWithProfile()
        val viewModel = loaded()
        cloud.addUser("anna", "Anna", "ANNA2345")
        cloud.requests += "anna" to "me"
        val gate = CompletableDeferred<Unit>().also { cloud.upsertGate = it }

        viewModel.onScreenEntered()
        runCurrent()
        assertTrue("Stand bleibt stehen", viewModel.content().busy)

        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf("anna"), viewModel.content().incoming.map { it.uid })
        assertFalse(viewModel.content().busy)
    }

    @Test
    fun laedtEigenenCodeFreundeUndAnfragen() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedInWithProfile()
        cloud.addUser("anna", "Anna", "ANNA2345")
        cloud.requests += "anna" to "me"

        val state = loaded().content()

        assertEquals(cloud.profiles.getValue("me").friendCode, state.ownFriendCode)
        assertEquals("Tom", cloud.profiles.getValue("me").displayName)
        assertEquals(listOf(FriendEntry("anna", "Anna", "ANNA2345")), state.incoming)
        assertTrue(state.friends.isEmpty())
        assertFalse(state.busy)
    }

    @Test
    fun offlineBeimLadenZeigtOfflineFehlerUndRetryLaedt() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedInWithProfile()
        cloud.failure = OnlineException(OnlineError.NETWORK)

        val viewModel = loaded()
        assertEquals(FriendsUiState.Error(offline = true), viewModel.uiState.value)

        cloud.failure = null
        viewModel.refresh()
        runCurrent()
        assertTrue(viewModel.uiState.value is FriendsUiState.Content)
    }

    @Test
    fun sonstigerFehlerBeimLaden() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedInWithProfile()
        cloud.failure = OnlineException(OnlineError.UNKNOWN)

        assertEquals(FriendsUiState.Error(offline = false), loaded().uiState.value)
    }

    @Test
    fun anfrageSendenLeertEingabeUndZeigtAusgehend() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedInWithProfile()
        cloud.addUser("anna", "Anna", "ANNA2345")
        val viewModel = loaded()

        viewModel.onCodeInputChange("anna-2345")
        viewModel.sendRequest()
        runCurrent()

        assertEquals(FriendsMessage.REQUEST_SENT, viewModel.message.value)
        assertEquals("", viewModel.codeInput.value)
        assertEquals(listOf("anna"), viewModel.content().outgoing.map { it.uid })
    }

    @Test
    fun fehlerhafteEingabenBehaltenEingabe() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedInWithProfile()
        val viewModel = loaded()
        val ownCode = viewModel.content().ownFriendCode

        val cases = listOf(
            "abc" to FriendsMessage.INVALID_CODE,
            "ZZZZ2345" to FriendsMessage.UNKNOWN_CODE,
            ownCode to FriendsMessage.OWN_CODE,
        )
        cases.forEach { (input, expected) ->
            viewModel.onCodeInputChange(input)
            viewModel.sendRequest()
            runCurrent()
            assertEquals(input, expected, viewModel.message.value)
            assertEquals(input, viewModel.codeInput.value)
            viewModel.onMessageShown()
        }
        assertTrue(cloud.requests.isEmpty())
    }

    @Test
    fun bereitsBefreundetUndBereitsGesendet() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedInWithProfile()
        cloud.addUser("anna", "Anna", "ANNA2345")
        cloud.addUser("ben", "Ben", "BENB2345")
        cloud.friendships += FriendIds.friendship("me", "anna")
        cloud.requests += "me" to "ben"
        val viewModel = loaded()

        viewModel.onCodeInputChange("ANNA2345")
        viewModel.sendRequest()
        runCurrent()
        assertEquals(FriendsMessage.ALREADY_FRIENDS, viewModel.message.value)

        viewModel.onCodeInputChange("BENB2345")
        viewModel.sendRequest()
        runCurrent()
        assertEquals(FriendsMessage.ALREADY_SENT, viewModel.message.value)
    }

    @Test
    fun gegenseitigeAnfrageWirdZurFreundschaft() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedInWithProfile()
        cloud.addUser("anna", "Anna", "ANNA2345")
        cloud.requests += "anna" to "me"
        val viewModel = loaded()

        viewModel.onCodeInputChange("ANNA2345")
        viewModel.sendRequest()
        runCurrent()

        assertEquals(FriendsMessage.NOW_FRIENDS, viewModel.message.value)
        assertEquals(listOf("anna"), viewModel.content().friends.map { it.uid })
        assertTrue(viewModel.content().incoming.isEmpty())
    }

    @Test
    fun annehmenAblehnenZurueckziehenEntfernen() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedInWithProfile()
        cloud.addUser("anna", "Anna", "ANNA2345")
        cloud.addUser("ben", "Ben", "BENB2345")
        cloud.addUser("carla", "Carla", "CARA2345")
        cloud.requests += "anna" to "me"
        cloud.requests += "ben" to "me"
        cloud.requests += "me" to "carla"
        val viewModel = loaded()

        viewModel.accept("anna")
        runCurrent()
        assertEquals(FriendsMessage.ACCEPTED, viewModel.message.value)
        assertEquals(listOf("anna"), viewModel.content().friends.map { it.uid })

        viewModel.decline("ben")
        runCurrent()
        assertEquals(FriendsMessage.DECLINED, viewModel.message.value)
        assertTrue(viewModel.content().incoming.isEmpty())

        viewModel.cancel("carla")
        runCurrent()
        assertEquals(FriendsMessage.CANCELLED, viewModel.message.value)
        assertTrue(viewModel.content().outgoing.isEmpty())

        viewModel.remove("anna")
        runCurrent()
        assertEquals(FriendsMessage.REMOVED, viewModel.message.value)
        assertTrue(viewModel.content().friends.isEmpty())
        assertTrue(cloud.friendships.isEmpty())
    }

    @Test
    fun offlineBeiAktionBehaeltListeUndMeldetVerbindung() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedInWithProfile()
        cloud.addUser("anna", "Anna", "ANNA2345")
        cloud.friendships += FriendIds.friendship("me", "anna")
        val viewModel = loaded()

        cloud.failure = OnlineException(OnlineError.NETWORK)
        viewModel.remove("anna")
        runCurrent()

        assertEquals(FriendsMessage.NETWORK_ERROR, viewModel.message.value)
        val state = viewModel.content()
        assertEquals(listOf("anna"), state.friends.map { it.uid })
        assertFalse(state.busy)
    }

    @Test
    fun sonstigerFehlerBeiAktion() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedInWithProfile()
        val viewModel = loaded()

        // Anfrage existiert nicht mehr (z.B. schon zurueckgezogen): Fake wirft.
        viewModel.accept("ghost")
        runCurrent()

        assertEquals(FriendsMessage.ACTION_FAILED, viewModel.message.value)
        assertFalse(viewModel.content().busy)
    }

    @Test
    fun aktualisierenOfflineBehaeltGeladenenStand() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        signedInWithProfile()
        val viewModel = loaded()

        cloud.failure = OnlineException(OnlineError.NETWORK)
        viewModel.refresh()
        runCurrent()

        assertEquals(FriendsMessage.NETWORK_ERROR, viewModel.message.value)
        assertFalse(viewModel.content().busy)
    }

    @Test
    fun aktionenOhneGeladenenStandWerdenIgnoriert() = runTest(mainDispatcherRule.testDispatcher.scheduler) {
        val viewModel = loaded() // abgemeldet

        viewModel.accept("anna")
        viewModel.onCodeInputChange("ANNA2345")
        viewModel.sendRequest()
        runCurrent()

        assertNull(viewModel.message.value)
        assertTrue(cloud.calls.isEmpty())
    }
}
