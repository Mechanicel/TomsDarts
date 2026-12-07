package com.mechanicel.tomsdarts.online

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Ein Eintrag der Freunde-/Anfragen-Liste.
 *
 * @param displayName Anzeigename aus `profiles/{uid}`; `null`, wenn das Profil
 *   fehlt (z.B. Konto inzwischen geloescht).
 * @param friendCode Freundescode des Gegenuebers (falls bekannt).
 */
data class FriendEntry(
    val uid: String,
    val displayName: String?,
    val friendCode: String?,
)

/** Gesamtstand des Freunde-Screens. */
data class FriendsOverview(
    val ownFriendCode: String,
    val friends: List<FriendEntry>,
    val incoming: List<FriendEntry>,
    val outgoing: List<FriendEntry>,
)

/** Ergebnis von [FriendsRepository.sendRequest]. */
enum class SendRequestResult {
    /** Anfrage gesendet. */
    SENT,

    /** Das Gegenueber hatte schon angefragt: direkt angenommen, jetzt befreundet. */
    ACCEPTED_INCOMING,

    /** Eingabe ist kein gueltiger Freundescode. */
    INVALID_CODE,

    /** Kein Nutzer mit diesem Code. */
    UNKNOWN_CODE,

    /** Eigener Code eingegeben. */
    OWN_CODE,

    /** Bereits befreundet. */
    ALREADY_FRIENDS,

    /** Anfrage an diesen Nutzer ist schon offen. */
    ALREADY_SENT,
}

/**
 * Fachlogik der Freunde (ADR-0045) ueber [CloudProfileStore] und [FriendsStore]:
 * Anfragen per Freundescode, annehmen/ablehnen/zurueckziehen, Freund entfernen.
 * Rein Kotlin, damit sie mit Fakes testbar ist; Fehler der Stores
 * ([OnlineException]) werden durchgereicht.
 */
class FriendsRepository(
    private val profileStore: CloudProfileStore,
    private val friendsStore: FriendsStore,
) {

    /**
     * Stellt das eigene Cloud-Profil sicher (inkl. Freundescode) und laedt
     * Freunde sowie ein-/ausgehende Anfragen, jeweils mit Anzeigenamen.
     */
    suspend fun loadOverview(uid: String, displayName: String): FriendsOverview = coroutineScope {
        val ownCode = profileStore.upsertProfile(uid, cloudDisplayName(displayName))
        val friends = async { resolve(friendsStore.friendUids(uid)) }
        val incoming = async { resolve(friendsStore.incomingRequestUids(uid)) }
        val outgoing = async { resolve(friendsStore.outgoingRequestUids(uid)) }
        FriendsOverview(
            ownFriendCode = ownCode,
            friends = friends.await(),
            incoming = incoming.await(),
            outgoing = outgoing.await(),
        )
    }

    /**
     * Sendet eine Anfrage an den Inhaber von [rawCode]. Liegt bereits eine
     * Gegenanfrage vor, wird diese angenommen statt eine zweite anzulegen.
     */
    suspend fun sendRequest(uid: String, rawCode: String): SendRequestResult {
        val code = FriendCodes.normalize(rawCode) ?: return SendRequestResult.INVALID_CODE
        val target = profileStore.uidForFriendCode(code) ?: return SendRequestResult.UNKNOWN_CODE
        return when {
            target == uid -> SendRequestResult.OWN_CODE
            friendsStore.areFriends(uid, target) -> SendRequestResult.ALREADY_FRIENDS
            friendsStore.requestExists(from = target, to = uid) -> {
                friendsStore.acceptRequest(from = target, to = uid)
                SendRequestResult.ACCEPTED_INCOMING
            }
            friendsStore.requestExists(from = uid, to = target) -> SendRequestResult.ALREADY_SENT
            else -> {
                friendsStore.createRequest(from = uid, to = target)
                SendRequestResult.SENT
            }
        }
    }

    /** Nimmt die Anfrage von [fromUid] an. */
    suspend fun accept(uid: String, fromUid: String) =
        friendsStore.acceptRequest(from = fromUid, to = uid)

    /** Lehnt die Anfrage von [fromUid] ab. */
    suspend fun decline(uid: String, fromUid: String) =
        friendsStore.deleteRequest(from = fromUid, to = uid)

    /** Zieht die eigene Anfrage an [toUid] zurueck. */
    suspend fun cancel(uid: String, toUid: String) =
        friendsStore.deleteRequest(from = uid, to = toUid)

    /** Entfernt [friendUid] als Freund (fuer beide Seiten). */
    suspend fun remove(uid: String, friendUid: String) =
        friendsStore.removeFriendship(uid, friendUid)

    /** Loest UIDs in Eintraege mit Anzeigenamen auf, sortiert nach Name. */
    private suspend fun resolve(uids: List<String>): List<FriendEntry> = coroutineScope {
        uids.distinct()
            .map { uid -> async { profileStore.publicProfile(uid) to uid } }
            .awaitAll()
            .map { (profile, uid) -> FriendEntry(uid, profile?.displayName, profile?.friendCode) }
            .sortedWith(compareBy(nullsLast(String.CASE_INSENSITIVE_ORDER)) { it.displayName })
    }
}
