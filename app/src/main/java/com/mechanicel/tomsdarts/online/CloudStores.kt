package com.mechanicel.tomsdarts.online

import java.security.SecureRandom
import kotlin.random.Random
import kotlin.random.asKotlinRandom

/**
 * SDK-freie Schnittstellen und Modelle der Firestore-Schicht (ADR-0045).
 * Implementierungen: [FirestoreCloudProfileStore], [FirestoreFriendsStore];
 * Tests nutzen In-Memory-Fakes. Fehler werden als [OnlineException] geworfen.
 * Das Erzeugen einer Implementierung darf Firebase nicht initialisieren.
 */

/**
 * Oeffentliches Minimal-Profil (`profiles/{uid}`): nur das, was Freunde sehen
 * duerfen. Private Kontodaten bleiben in `users/{uid}`.
 */
data class PublicProfile(
    val uid: String,
    val displayName: String,
    val friendCode: String,
)

/** Nutzer-Dokumente: `users/{uid}`, `profiles/{uid}`, `friendCodes/{code}`. */
interface CloudProfileStore {

    /**
     * Legt beim ersten Aufruf `users/{uid}` + `profiles/{uid}` an und reserviert
     * dabei transaktional einen eindeutigen Freundescode; spaeter wird nur der
     * Anzeigename aktualisiert (ohne Schreibzugriff, wenn er gleich bleibt).
     *
     * @return der eigene Freundescode.
     */
    suspend fun upsertProfile(uid: String, displayName: String): String

    /** UID zum Freundescode [code] (normalisiert) oder `null`, wenn unbekannt. */
    suspend fun uidForFriendCode(code: String): String?

    /** Oeffentliches Profil von [uid] oder `null` (z.B. Konto geloescht). */
    suspend fun publicProfile(uid: String): PublicProfile?

    /** Loescht `users/{uid}`, `profiles/{uid}` und den Freundescode von [uid]. */
    suspend fun deleteProfile(uid: String)
}

/**
 * Freundschaften (`friendships/{uidA_uidB}`, sortiertes Paar) und Anfragen
 * (`friendRequests/{from_to}`), siehe ADR-0045.
 */
interface FriendsStore {

    /** UIDs aller Freunde von [uid]. */
    suspend fun friendUids(uid: String): List<String>

    /** Absender-UIDs der an [uid] gerichteten offenen Anfragen. */
    suspend fun incomingRequestUids(uid: String): List<String>

    /** Empfaenger-UIDs der von [uid] gesendeten offenen Anfragen. */
    suspend fun outgoingRequestUids(uid: String): List<String>

    /** Sind [a] und [b] befreundet? */
    suspend fun areFriends(a: String, b: String): Boolean

    /** Gibt es eine offene Anfrage von [from] an [to]? */
    suspend fun requestExists(from: String, to: String): Boolean

    /** Legt eine Anfrage von [from] an [to] an. */
    suspend fun createRequest(from: String, to: String)

    /**
     * Nimmt die Anfrage von [from] an [to] an: Freundschaft anlegen, Anfrage
     * (und eine evtl. Gegenanfrage) loeschen - atomar.
     */
    suspend fun acceptRequest(from: String, to: String)

    /** Loescht die Anfrage von [from] an [to] (ablehnen bzw. zurueckziehen). */
    suspend fun deleteRequest(from: String, to: String)

    /** Beendet die Freundschaft zwischen [a] und [b] (fuer beide Seiten). */
    suspend fun removeFriendship(a: String, b: String)

    /** Loescht alle Freundschaften und Anfragen, an denen [uid] beteiligt ist. */
    suspend fun deleteAllFor(uid: String)
}

/**
 * Echter [CloudDataCleaner] (ADR-0045/0046): erst der oeffentliche
 * Leaderboard-Eintrag, dann Freundschaften/Anfragen, zuletzt die
 * Nutzer-Dokumente - so bleiben bei einem Abbruch keine verwaisten
 * Freundschaften auf ein bereits geloeschtes Profil zurueck.
 */
class CloudAccountCleaner(
    private val profileStore: CloudProfileStore,
    private val friendsStore: FriendsStore,
    private val leaderboardCleaner: LeaderboardEntryCleaner? = null,
) : CloudDataCleaner {
    override suspend fun deleteCloudData(uid: String) {
        leaderboardCleaner?.deleteEntryForAccountDeletion(uid)
        friendsStore.deleteAllFor(uid)
        profileStore.deleteProfile(uid)
    }
}

/** Loescht den Leaderboard-Eintrag beim Konto loeschen (ADR-0046). */
fun interface LeaderboardEntryCleaner {
    suspend fun deleteEntryForAccountDeletion(uid: String)
}

/** Freundescodes: 8 Zeichen aus einem eindeutigen Alphabet (ohne 0/O, 1/I/L). */
object FriendCodes {

    /** Erlaubte Zeichen - identisch zum Regex in `firestore.rules`. */
    const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"

    /** Laenge eines Freundescodes. */
    const val LENGTH = 8

    private val secureRandom: Random = SecureRandom().asKotlinRandom()

    /** Erzeugt einen zufaelligen Code (Eindeutigkeit sichert die Reservierung). */
    fun generate(random: Random = secureRandom): String =
        buildString(LENGTH) { repeat(LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }

    /**
     * Normalisiert eine Eingabe (Grossbuchstaben, ohne Leer-/Bindestriche) und
     * liefert `null`, wenn sie kein gueltiger Code ist.
     */
    fun normalize(input: String): String? {
        val cleaned = input.uppercase().filterNot { it.isWhitespace() || it == '-' }
        return cleaned.takeIf { it.length == LENGTH && it.all { c -> c in ALPHABET } }
    }

    /** Anzeigeform mit Bindestrich in der Mitte, z.B. `ABCD-EFGH`. */
    fun format(code: String): String =
        if (code.length == LENGTH) "${code.take(LENGTH / 2)}-${code.drop(LENGTH / 2)}" else code
}

/** Dokument-IDs der Freunde-Collections (ADR-0045). */
object FriendIds {

    /** `friendships/{id}`: sortiertes UID-Paar, fuer beide Seiten gleich. */
    fun friendship(a: String, b: String): String = if (a < b) "${a}_$b" else "${b}_$a"

    /** `friendRequests/{id}`: gerichtet von [from] an [to]. */
    fun request(from: String, to: String): String = "${from}_$to"
}

/** Maximale Laenge des oeffentlichen Anzeigenamens (wie in `firestore.rules`). */
const val MAX_DISPLAY_NAME_LENGTH = 60

/** Bereitet einen lokalen Spielernamen als Anzeigenamen auf (getrimmt, gekuerzt). */
fun cloudDisplayName(name: String): String = name.trim().take(MAX_DISPLAY_NAME_LENGTH)
