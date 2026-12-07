package com.mechanicel.tomsdarts.online

import com.mechanicel.tomsdarts.data.entity.Player
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Tests fuer [AccountRepository] (ADR-0044) mit Fakes: Login/Logout/Loeschen,
 * Reihenfolge der Loeschschritte und - zentral - dass ohne lokales Konto das
 * [AuthGateway] (also Firebase) nie angefasst wird.
 */
class AccountRepositoryTest {

    private val gateway = FakeAuthGateway()
    private val cleanedUids = mutableListOf<String>()
    /** Gateway-Aufrufe zum Zeitpunkt der Cloud-Loeschung (prueft die Reihenfolge). */
    private val gatewayCallsAtClean = mutableListOf<List<String>>()
    private val store = AccountLocalStore(InMemoryPreferencesDataStore())
    private val repository = AccountRepository(
        localStore = store,
        authGateway = gateway,
        cloudDataCleaner = CloudDataCleaner { uid ->
            cleanedUids += uid
            gatewayCallsAtClean += gateway.calls.toList()
        },
    )

    @Test
    fun verifySessionOhneKontoBeruehrtFirebaseNicht() = runTest {
        repository.verifySession()

        assertTrue("Gateway darf offline nicht angefasst werden", gateway.calls.isEmpty())
    }

    @Test
    fun signInSpeichertKontoLokal() = runTest {
        val user = repository.signIn("tok")

        assertEquals("uid-1", user.uid)
        assertEquals(listOf("signIn:tok"), gateway.calls)
        assertEquals(LocalAccount("uid-1", "tom@example.com"), repository.account.first())
    }

    @Test
    fun signInFehlerSpeichertNichts() = runTest {
        gateway.failure = OnlineException(OnlineError.NETWORK)

        try {
            repository.signIn("tok")
            fail("OnlineException erwartet")
        } catch (expected: OnlineException) {
            assertEquals(OnlineError.NETWORK, expected.error)
        }
        assertNull(repository.account.first())
    }

    @Test
    fun verifySessionBehaeltPassendeSitzung() = runTest {
        repository.signIn("tok")

        repository.verifySession()

        assertEquals("uid-1", repository.account.first()?.uid)
    }

    @Test
    fun verifySessionOhneFirebaseSitzungEntferntLokalesKonto() = runTest {
        repository.signIn("tok")
        gateway.user = null

        repository.verifySession()

        assertNull(repository.account.first())
    }

    @Test
    fun verifySessionMitAndererUidEntferntLokalesKonto() = runTest {
        repository.signIn("tok")
        gateway.user = AccountUser("fremd", null)

        repository.verifySession()

        assertNull(repository.account.first())
    }

    @Test
    fun signOutEntferntKontoUndVerknuepfung() = runTest {
        repository.signIn("tok")
        repository.linkPlayer(3)

        repository.signOut()

        assertNull(repository.account.first())
        assertEquals("signOut", gateway.calls.last())
    }

    @Test
    fun signOutFehlerBehaeltLokalesKonto() = runTest {
        repository.signIn("tok")
        gateway.failure = OnlineException(OnlineError.UNKNOWN)

        try {
            repository.signOut()
            fail("OnlineException erwartet")
        } catch (expected: OnlineException) {
            // erwartet
        }
        assertEquals("uid-1", repository.account.first()?.uid)
    }

    @Test
    fun deleteAccountReihenfolgeReauthCloudNutzerLokal() = runTest {
        repository.signIn("tok")
        repository.linkPlayer(3)

        repository.deleteAccount("frisch")

        assertEquals(listOf("uid-1"), cleanedUids)
        // Zum Zeitpunkt der Cloud-Loeschung: re-authentifiziert, Nutzer noch nicht geloescht.
        assertEquals(listOf(listOf("signIn:tok", "reauth:frisch")), gatewayCallsAtClean)
        assertEquals(listOf("signIn:tok", "reauth:frisch", "delete"), gateway.calls)
        assertNull(repository.account.first())
    }

    @Test
    fun reauthFehlerLaesstCloudDatenUndKontoUnangetastet() = runTest {
        repository.signIn("tok")
        gateway.reauthFailure = OnlineException(OnlineError.UNKNOWN)

        try {
            repository.deleteAccount("frisch")
            fail("OnlineException erwartet")
        } catch (expected: OnlineException) {
            // erwartet
        }
        assertTrue("Cloud-Daten duerfen nicht geloescht werden", cleanedUids.isEmpty())
        assertTrue(gateway.calls.none { it == "delete" })
        assertEquals("uid-1", repository.account.first()?.uid)
    }

    @Test
    fun deleteAccountFehlerBehaeltLokalesKonto() = runTest {
        repository.signIn("tok")
        gateway.failure = OnlineException(OnlineError.NETWORK)

        try {
            repository.deleteAccount("frisch")
            fail("OnlineException erwartet")
        } catch (expected: OnlineException) {
            // erwartet
        }
        assertEquals("uid-1", repository.account.first()?.uid)
    }

    @Test
    fun cloudDatenFehlerLoeschtNutzerNicht() = runTest {
        val failing = AccountRepository(
            localStore = store,
            authGateway = gateway,
            cloudDataCleaner = { throw OnlineException(OnlineError.NETWORK) },
        )
        failing.signIn("tok")

        try {
            failing.deleteAccount("frisch")
            fail("OnlineException erwartet")
        } catch (expected: OnlineException) {
            // erwartet
        }
        assertTrue(gateway.calls.none { it == "delete" })
        assertEquals("uid-1", failing.account.first()?.uid)
    }

    @Test
    fun linkPlayerSpeichertVerknuepfung() = runTest {
        repository.signIn("tok")

        repository.linkPlayer(5)

        assertEquals(5L, repository.account.first()?.linkedPlayerId)
    }

    @Test
    fun anzeigenameIstNameDesVerknuepftenSpielers() {
        val players = listOf(Player(1, "Tom", 0), Player(2, "Anna", 0))

        assertEquals("Anna", resolveDisplayName(2, players))
    }

    @Test
    fun anzeigenameOhneVerknuepfungIstNull() {
        assertNull(resolveDisplayName(null, listOf(Player(1, "Tom", 0))))
    }

    @Test
    fun anzeigenameBeiGeloeschtemSpielerIstNull() {
        assertNull(resolveDisplayName(9, listOf(Player(1, "Tom", 0))))
    }

    @Test
    fun defaultCleanerIstNoOp() = runTest {
        CloudDataCleaner.NoCloudData.deleteCloudData("u")
    }

    @Test
    fun cloudProfilSyncOhneKontoBeruehrtCloudNicht() = runTest {
        val cloud = FakeCloud()
        val repo = AccountRepository(store, gateway, cloudProfileStore = cloud)

        repo.syncCloudProfile("Tom")

        assertTrue(cloud.calls.isEmpty())
        assertTrue(gateway.calls.isEmpty())
    }

    @Test
    fun cloudProfilSyncSchreibtAnzeigenameUnterEigenerUid() = runTest {
        val cloud = FakeCloud()
        val repo = AccountRepository(store, gateway, cloudProfileStore = cloud)
        repo.signIn("tok")

        repo.syncCloudProfile("  Tom ")
        repo.syncCloudProfile("   ")

        assertEquals(listOf("upsert:uid-1:Tom"), cloud.calls)
        assertEquals("Tom", cloud.profiles.getValue("uid-1").displayName)
    }
}
