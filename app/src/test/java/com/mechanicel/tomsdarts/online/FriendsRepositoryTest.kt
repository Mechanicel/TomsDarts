package com.mechanicel.tomsdarts.online

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.random.Random

/** Tests der Freunde-Fachlogik, Freundescodes und Cloud-Bereinigung (ADR-0045) mit [FakeCloud]. */
class FriendsRepositoryTest {

    private val cloud = FakeCloud()
    private val repository = FriendsRepository(cloud, cloud)

    private fun anna() = cloud.addUser("anna", "Anna", "ANNA2345")
    private fun ben() = cloud.addUser("ben", "Ben", "BENB2345")

    // --- Freundescodes / IDs ---

    @Test
    fun generierterCodeHatAchtEindeutigeZeichen() {
        repeat(200) {
            val code = FriendCodes.generate(Random(it))
            assertEquals(8, code.length)
            assertTrue(code.all { c -> c in FriendCodes.ALPHABET })
            assertEquals(code, FriendCodes.normalize(code))
        }
        listOf('0', 'O', '1', 'I', 'L').forEach { assertFalse(it in FriendCodes.ALPHABET) }
    }

    @Test
    fun codeEingabeWirdNormalisiert() {
        assertEquals("ABCD2345", FriendCodes.normalize(" abcd-2345 "))
        assertEquals("ABCD2345", FriendCodes.normalize("ABCD 2345"))
        assertNull(FriendCodes.normalize("ABCD234"))
        assertNull(FriendCodes.normalize("ABCD23456"))
        assertNull(FriendCodes.normalize("ABCD2340"))
        assertNull(FriendCodes.normalize(""))
        assertEquals("ABCD-2345", FriendCodes.format("ABCD2345"))
    }

    @Test
    fun freundschaftsIdIstSortiertUndSymmetrisch() {
        assertEquals("a_b", FriendIds.friendship("a", "b"))
        assertEquals("a_b", FriendIds.friendship("b", "a"))
        assertEquals("b_a", FriendIds.request("b", "a"))
    }

    @Test
    fun anzeigenameWirdGetrimmtUndGekuerzt() {
        assertEquals("Tom", cloudDisplayName("  Tom "))
        assertEquals(MAX_DISPLAY_NAME_LENGTH, cloudDisplayName("x".repeat(100)).length)
    }

    // --- Uebersicht ---

    @Test
    fun uebersichtLegtProfilAnUndLoestNamenAuf() = runTest {
        anna()
        ben()
        cloud.friendships += FriendIds.friendship("me", "ben")
        cloud.requests += "anna" to "me"
        cloud.requests += "me" to "ghost"

        val overview = repository.loadOverview("me", " Tom ")

        assertEquals("Tom", cloud.profiles.getValue("me").displayName)
        assertEquals(cloud.profiles.getValue("me").friendCode, overview.ownFriendCode)
        assertEquals(listOf(FriendEntry("ben", "Ben", "BENB2345")), overview.friends)
        assertEquals(listOf(FriendEntry("anna", "Anna", "ANNA2345")), overview.incoming)
        assertEquals(listOf(FriendEntry("ghost", null, null)), overview.outgoing)
    }

    @Test
    fun freundescodeBleibtBeiUmbenennungGleich() = runTest {
        val first = repository.loadOverview("me", "Tom").ownFriendCode
        val second = repository.loadOverview("me", "Thomas").ownFriendCode
        assertEquals(first, second)
        assertEquals("Thomas", cloud.profiles.getValue("me").displayName)
    }

    @Test
    fun freundeSindNachNameSortiertUnbekannteZuletzt() = runTest {
        cloud.addUser("z", "zora", "ZURA2345")
        cloud.addUser("a", "Adam", "ADAM2345")
        listOf("z", "ghost", "a").forEach { cloud.friendships += FriendIds.friendship("me", it) }

        val names = repository.loadOverview("me", "Tom").friends.map { it.displayName }

        assertEquals(listOf("Adam", "zora", null), names)
    }

    // --- Anfrage senden ---

    @Test
    fun anfragePerCodeWirdGesendet() = runTest {
        anna()
        assertEquals(SendRequestResult.SENT, repository.sendRequest("me", "anna-2345"))
        assertTrue(("me" to "anna") in cloud.requests)
    }

    @Test
    fun ungueltigerCodeFragtCloudNichtAn() = runTest {
        assertEquals(SendRequestResult.INVALID_CODE, repository.sendRequest("me", "xyz"))
        assertTrue(cloud.calls.isEmpty())
    }

    @Test
    fun unbekannterCode() = runTest {
        assertEquals(SendRequestResult.UNKNOWN_CODE, repository.sendRequest("me", "ZZZZ2345"))
        assertTrue(cloud.requests.isEmpty())
    }

    @Test
    fun eigenerCode() = runTest {
        val own = repository.loadOverview("me", "Tom").ownFriendCode
        assertEquals(SendRequestResult.OWN_CODE, repository.sendRequest("me", own))
        assertTrue(cloud.requests.isEmpty())
    }

    @Test
    fun doppelteAnfrage() = runTest {
        anna()
        repository.sendRequest("me", "ANNA2345")
        assertEquals(SendRequestResult.ALREADY_SENT, repository.sendRequest("me", "ANNA2345"))
        assertEquals(1, cloud.requests.size)
    }

    @Test
    fun bereitsBefreundet() = runTest {
        anna()
        cloud.friendships += FriendIds.friendship("me", "anna")
        assertEquals(SendRequestResult.ALREADY_FRIENDS, repository.sendRequest("me", "ANNA2345"))
        assertTrue(cloud.requests.isEmpty())
    }

    @Test
    fun gegenanfrageWirdDirektAngenommen() = runTest {
        anna()
        cloud.requests += "anna" to "me"

        assertEquals(SendRequestResult.ACCEPTED_INCOMING, repository.sendRequest("me", "ANNA2345"))

        assertTrue(FriendIds.friendship("me", "anna") in cloud.friendships)
        assertTrue("keine Anfragen mehr offen", cloud.requests.isEmpty())
    }

    // --- Annehmen / Ablehnen / Zurueckziehen / Entfernen ---

    @Test
    fun annehmenMachtBeideSeitenZuFreunden() = runTest {
        anna()
        cloud.requests += "anna" to "me"

        repository.accept("me", "anna")

        assertEquals(listOf("anna"), cloud.friendUids("me"))
        assertEquals(listOf("me"), cloud.friendUids("anna"))
        assertTrue(cloud.requests.isEmpty())
    }

    @Test
    fun annehmenRaeumtAnfragenInBeideRichtungenAuf() = runTest {
        anna()
        cloud.requests += "anna" to "me"
        cloud.requests += "me" to "anna"

        repository.accept("me", "anna")

        assertTrue(cloud.requests.isEmpty())
    }

    @Test
    fun ablehnenUndZurueckziehenLoeschenNurDieJeweiligeAnfrage() = runTest {
        cloud.requests += "anna" to "me"
        cloud.requests += "me" to "ben"

        repository.decline("me", "anna")
        assertEquals(setOf("me" to "ben"), cloud.requests)

        repository.cancel("me", "ben")
        assertTrue(cloud.requests.isEmpty())
        assertTrue(cloud.friendships.isEmpty())
    }

    @Test
    fun entfernenGiltFuerBeideSeiten() = runTest {
        cloud.friendships += FriendIds.friendship("me", "anna")
        cloud.friendships += FriendIds.friendship("me", "ben")

        repository.remove("me", "anna")

        assertEquals(listOf("ben"), cloud.friendUids("me"))
        assertTrue(cloud.friendUids("anna").isEmpty())
    }

    @Test
    fun offlineFehlerWirdDurchgereicht() = runTest {
        cloud.failure = OnlineException(OnlineError.NETWORK)
        try {
            repository.sendRequest("me", "ANNA2345")
            fail("OnlineException erwartet")
        } catch (e: OnlineException) {
            assertEquals(OnlineError.NETWORK, e.error)
        }
    }

    // --- Cloud-Bereinigung beim Konto-Loeschen ---

    @Test
    fun cleanerLoeschtEigeneDatenUndLaesstFremdeStehen() = runTest {
        anna()
        ben()
        repository.loadOverview("me", "Tom")
        cloud.friendships += FriendIds.friendship("me", "anna")
        cloud.friendships += FriendIds.friendship("anna", "ben")
        cloud.requests += "ben" to "me"
        cloud.requests += "me" to "ghost"
        cloud.requests += "ben" to "anna"

        CloudAccountCleaner(cloud, cloud).deleteCloudData("me")

        assertNull(cloud.profiles["me"])
        assertFalse(cloud.codes.containsValue("me"))
        assertEquals(setOf(FriendIds.friendship("anna", "ben")), cloud.friendships)
        assertEquals(setOf("ben" to "anna"), cloud.requests)
        assertEquals("Freunde-Daten vor dem Profil", listOf("deleteAllFor:me", "deleteProfile:me"), cloud.calls.takeLast(2))
    }
}
