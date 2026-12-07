package com.mechanicel.tomsdarts.online

import com.mechanicel.tomsdarts.analytics.AnalyticsDart
import com.mechanicel.tomsdarts.analytics.AnalyticsLeg
import com.mechanicel.tomsdarts.analytics.AnalyticsVisit
import com.mechanicel.tomsdarts.data.entity.Player
import com.mechanicel.tomsdarts.game.GameModeCatalog
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests fuer [LeaderboardRepository] + [LeaderboardAutoUpload] (ADR-0046) mit Fakes. */
class LeaderboardRepositoryTest {

    private val store = AccountLocalStore(InMemoryPreferencesDataStore())
    private val leaderboard = FakeLeaderboardStore()
    private val cloud = FakeCloud()
    private val playerDao = FakePlayerDao(listOf(Player(id = 1, name = "Tom", createdAt = 0)))
    private var legsRequested = 0

    /** Ein beendetes X01-Leg von Spieler 1 mit 3 Aufnahmen zu je 60 Punkten. */
    private val oneLeg = AnalyticsLeg(
        legId = 1, matchId = 1, modeType = GameModeCatalog.X01, startScore = 501, doubleOut = true,
        matchStartedAt = 0, setNumber = null, legNumber = 1, winnerId = null, finished = true,
        visits = (0 until 3).map { i ->
            AnalyticsVisit(i.toLong(), i, 1, false, 60, (1..3).map { AnalyticsDart(it, 20, 1, 20) })
        },
    )

    private val repository = LeaderboardRepository(
        localStore = store,
        playerNames = PlayerNameSource { id -> playerDao.getById(id)?.name },
        legsSource = X01LegsSource {
            legsRequested++
            listOf(oneLeg)
        },
        leaderboardStore = leaderboard,
        friendsStore = cloud,
    )

    private suspend fun signedIn(link: Boolean = true, share: Boolean = false) {
        store.saveAccount(AccountUser("me", null))
        if (link) store.linkPlayer(1)
        if (share) store.setShareStats(true)
    }

    private suspend fun shareFlag() = store.account.first()?.shareStats

    @Test
    fun abgemeldetKeineCloudAufrufe() = runTest {
        assertEquals(UploadResult.SIGNED_OUT, repository.uploadIfEnabled())
        assertEquals(UploadResult.SIGNED_OUT, repository.setShareStats(true))
        assertEquals(UploadResult.SIGNED_OUT, repository.setShareStats(false))
        assertTrue(leaderboard.calls.isEmpty())
        assertEquals("keine lokalen Statistiken gelesen", 0, legsRequested)
    }

    @Test
    fun teilenAusKeinUploadUndKeinNetz() = runTest {
        signedIn()
        assertEquals(UploadResult.DISABLED, repository.uploadIfEnabled())
        assertTrue(leaderboard.calls.isEmpty())
        assertEquals(0, legsRequested)
    }

    @Test
    fun einschaltenSpeichertUndLaedtKennzahlenHoch() = runTest {
        signedIn()
        assertEquals(UploadResult.UPLOADED, repository.setShareStats(true))
        assertEquals(true, shareFlag())
        assertEquals(LeaderboardStats("Tom", 60.0, 1, null, 60.0), leaderboard.docs["me"])
    }

    @Test
    fun einschaltenOhneProfilBleibtAusOhneNetz() = runTest {
        signedIn(link = false)
        assertEquals(UploadResult.NO_PROFILE, repository.setShareStats(true))
        assertEquals(false, shareFlag())
        assertTrue(leaderboard.calls.isEmpty())
    }

    @Test
    fun verknuepfterSpielerGeloeschtKeinUpload() = runTest {
        signedIn(share = true)
        playerDao.players.value = emptyList()
        assertEquals(UploadResult.NO_PROFILE, repository.uploadIfEnabled())
        assertTrue(leaderboard.calls.isEmpty())
    }

    @Test
    fun einschaltenOfflineBleibtAnUndWirftNetzwerkfehler() = runTest {
        signedIn()
        leaderboard.failure = OnlineException(OnlineError.NETWORK)
        val error = runCatching { repository.setShareStats(true) }.exceptionOrNull()
        assertEquals(OnlineError.NETWORK, (error as OnlineException).error)
        assertEquals(true, shareFlag())
    }

    @Test
    fun ausschaltenLoeschtEintragDannSchalter() = runTest {
        signedIn()
        repository.setShareStats(true)
        assertNull(repository.setShareStats(false))
        assertEquals(false, shareFlag())
        assertTrue(leaderboard.docs.isEmpty())
        assertEquals(listOf("upsert:me", "delete:me"), leaderboard.calls)
    }

    @Test
    fun ausschaltenScheitertSchalterBleibtAn() = runTest {
        signedIn(share = true)
        leaderboard.failure = OnlineException(OnlineError.NETWORK)
        assertTrue(runCatching { repository.setShareStats(false) }.isFailure)
        assertEquals(true, shareFlag())
    }

    @Test
    fun uploadIfEnabledLaedtAktuelleWerte() = runTest {
        signedIn(share = true)
        assertEquals(UploadResult.UPLOADED, repository.uploadIfEnabled())
        assertEquals(1, leaderboard.docs.getValue("me").x01Legs)
    }

    @Test
    fun globalFragtMitSchwelleUndLimitAb() = runTest {
        leaderboard.docs["a"] = testStats("A", 70.0, 20)
        leaderboard.docs["me"] = testStats("Me", 50.0, 10)
        leaderboard.docs["new"] = testStats("New", 90.0, 3)

        val rows = repository.loadGlobal("me")

        assertEquals(listOf("top:$LEADERBOARD_MIN_LEGS:$LEADERBOARD_LIMIT"), leaderboard.calls)
        assertEquals(listOf("a", "me"), rows.map { it.entry.uid })
        assertTrue(rows[1].isSelf)
    }

    @Test
    fun freundeMitSelbstPerIdGeladenUndLokalGerankt() = runTest {
        val friends = (1..12).map { "f$it" }
        friends.forEach { cloud.friendships += FriendIds.friendship("me", it) }
        leaderboard.docs["f1"] = testStats("F1", 40.0, 30)
        leaderboard.docs["f2"] = testStats("F2", 90.0, 2)
        leaderboard.docs["me"] = testStats("Me", 55.0, 11)
        leaderboard.docs["stranger"] = testStats("X", 99.0, 99)

        val rows = repository.loadFriends("me")

        assertEquals(listOf("me", "f1", "f2"), rows.map { it.entry.uid })
        assertEquals(listOf(1, 2, null), rows.map { it.rank })
        assertEquals("13 IDs in Bloecken zu hoechstens 10", listOf(10, 3), leaderboard.inQuerySizes)
    }

    @Test
    fun freundeFehlerWirdDurchgereicht() = runTest {
        cloud.failure = OnlineException(OnlineError.NETWORK)
        val error = runCatching { repository.loadFriends("me") }.exceptionOrNull()
        assertEquals(OnlineError.NETWORK, (error as OnlineException).error)
    }

    @Test
    fun autoUploadNachMatchBestEffort() = runTest {
        signedIn(share = true)
        val auto = LeaderboardAutoUpload(repository, backgroundScope)

        leaderboard.failure = OnlineException(OnlineError.NETWORK)
        auto.launchUpload().join()
        assertEquals("Fehler werden verschluckt", listOf("upsert:me"), leaderboard.calls)

        leaderboard.failure = null
        auto.launchUpload().join()
        assertEquals(1, leaderboard.docs.getValue("me").x01Legs)
    }

    @Test
    fun autoUploadOhneKontoOderTeilenAusKeinNetz() = runTest {
        val auto = LeaderboardAutoUpload(repository, backgroundScope)
        auto.launchUpload().join()
        signedIn()
        auto.launchUpload().join()
        assertTrue(leaderboard.calls.isEmpty())
    }

    @Test
    fun abmeldenBehaeltTeilenFuerDieselbeUid() = runTest {
        val gateway = FakeAuthGateway()
        val account = AccountRepository(store, gateway)
        account.signIn("t")
        store.setShareStats(true)

        account.signOut()
        assertNull(store.account.first())

        account.signIn("t")
        assertEquals("gleiches Konto: Teilen wieder an", true, shareFlag())

        account.signOut()
        gateway.signInResult = AccountUser("other", null)
        account.signIn("t")
        assertEquals("anderes Konto: Teilen aus", false, shareFlag())
    }

    @Test
    fun kontoLoeschenEntferntLeaderboardEintragUndSchalter() = runTest {
        val gateway = FakeAuthGateway()
        val account = AccountRepository(store, gateway, CloudAccountCleaner(cloud, cloud, repository))
        account.signIn("t")
        leaderboard.docs["uid-1"] = testStats("Tom", 50.0, 20)
        store.setShareStats(true)

        account.deleteAccount("fresh")

        assertFalse(leaderboard.docs.containsKey("uid-1"))
        assertEquals("delete:uid-1", leaderboard.calls.first())
        account.signIn("t")
        assertEquals(false, shareFlag())
    }

    @Test
    fun kontoLoeschenWartetAufLaufendenUploadUndLegtNichtsNeuAn() = runTest {
        val gateway = FakeAuthGateway()
        val account = AccountRepository(store, gateway, CloudAccountCleaner(cloud, cloud, repository))
        account.signIn("t")
        store.linkPlayer(1)
        store.setShareStats(true)
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        leaderboard.upsertGate = gate

        val upload = LeaderboardAutoUpload(repository, backgroundScope).launchUpload()
        testScheduler.runCurrent()
        val deletion = backgroundScope.launch { account.deleteAccount("fresh") }
        testScheduler.runCurrent()
        assertEquals("Loeschen wartet auf den Upload", listOf("upsert:uid-1"), leaderboard.calls)

        gate.complete(Unit)
        upload.join()
        deletion.join()
        // ein spaeterer Auto-Upload sieht den Schalter aus
        LeaderboardAutoUpload(repository, backgroundScope).launchUpload().join()

        assertEquals(listOf("upsert:uid-1", "delete:uid-1"), leaderboard.calls)
        assertFalse(leaderboard.docs.containsKey("uid-1"))
    }

    @Test
    fun kontoLoeschenFehlerStelltSchalterWiederHer() = runTest {
        signedIn(share = true)
        leaderboard.failure = OnlineException(OnlineError.NETWORK)
        assertTrue(runCatching { repository.deleteEntryForAccountDeletion("me") }.isFailure)
        assertEquals(true, shareFlag())
    }

    @Test
    fun teilenSchalterJeKontoGetrennt() = runTest {
        val gateway = FakeAuthGateway()
        val account = AccountRepository(store, gateway)
        account.signIn("t")
        store.setShareStats(true)
        account.signOut()

        gateway.signInResult = AccountUser("other", null)
        account.signIn("t")
        store.setShareStats(true)
        store.setShareStats(false)
        store.setShareStats(true)
        account.deleteAccount("fresh")

        gateway.signInResult = AccountUser("uid-1", null)
        account.signIn("t")
        assertEquals("Schalter von Konto A bleibt erhalten", true, shareFlag())
    }
}
