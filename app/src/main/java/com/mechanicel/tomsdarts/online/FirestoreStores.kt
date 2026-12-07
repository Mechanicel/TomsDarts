package com.mechanicel.tomsdarts.online

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/*
 * Firestore-Implementierungen der Cloud-Stores (ADR-0045). Datenmodell und
 * Security Rules: `firestore.rules` im Repo-Root.
 *
 * Offline-Verhalten: Lesen immer vom Server (Source.SERVER), Schreiben immer
 * per Transaktion - beides schlaegt ohne Netz fehl, statt still zu cachen bzw.
 * Schreibvorgaenge endlos in die Warteschlange zu stellen. Ein Timeout sichert
 * zusaetzlich gegen Haenger; alles wird auf [OnlineException] abgebildet.
 */

private const val USERS = "users"
private const val PROFILES = "profiles"
private const val FRIEND_CODES = "friendCodes"
private const val FRIENDSHIPS = "friendships"
private const val FRIEND_REQUESTS = "friendRequests"
private const val LEADERBOARD = "leaderboard"

private const val FIELD_DISPLAY_NAME = "displayName"
private const val FIELD_FRIEND_CODE = "friendCode"
private const val FIELD_CREATED_AT = "createdAt"
private const val FIELD_UPDATED_AT = "updatedAt"
private const val FIELD_UID = "uid"
private const val FIELD_MEMBERS = "members"
private const val FIELD_FROM = "from"
private const val FIELD_TO = "to"

/** Versuche, einen freien Freundescode zu finden (Kollision bei 31^8 praktisch nie). */
private const val CODE_ATTEMPTS = 5

/** Obergrenze je Firestore-Aufruf, danach gilt die Verbindung als weg. */
private const val TIMEOUT_MS = 15_000L

/** Fuehrt einen Firestore-Aufruf mit Timeout aus und bildet Fehler ab. */
private suspend fun <T> firestoreCall(block: suspend () -> T): T =
    try {
        withTimeout(TIMEOUT_MS) { block() }
    } catch (timeout: TimeoutCancellationException) {
        throw OnlineException(OnlineError.NETWORK, timeout)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (online: OnlineException) {
        throw online
    } catch (error: Exception) {
        throw OnlineException(mapFirebaseError(error), error)
    }

/** [CloudProfileStore] auf Firestore. */
class FirestoreCloudProfileStore(private val firebase: LazyFirebase) : CloudProfileStore {

    private val db: FirebaseFirestore get() = firebase.firestore

    private fun userRef(uid: String) = db.collection(USERS).document(uid)
    private fun profileRef(uid: String) = db.collection(PROFILES).document(uid)
    private fun codeRef(code: String) = db.collection(FRIEND_CODES).document(code)

    override suspend fun upsertProfile(uid: String, displayName: String): String = firestoreCall {
        db.runTransaction { tx ->
            val user = tx.get(userRef(uid))
            val existingCode = user.getString(FIELD_FRIEND_CODE)
            if (existingCode != null) {
                val profile = tx.get(profileRef(uid))
                val codeDoc = tx.get(codeRef(existingCode))
                if (!codeDoc.exists()) tx.set(codeRef(existingCode), mapOf(FIELD_UID to uid))
                if (user.getString(FIELD_DISPLAY_NAME) != displayName) {
                    tx.update(
                        userRef(uid),
                        mapOf(
                            FIELD_DISPLAY_NAME to displayName,
                            FIELD_UPDATED_AT to FieldValue.serverTimestamp(),
                        ),
                    )
                }
                if (profile.getString(FIELD_DISPLAY_NAME) != displayName ||
                    profile.getString(FIELD_FRIEND_CODE) != existingCode
                ) {
                    tx.set(profileRef(uid), profileData(displayName, existingCode))
                }
                existingCode
            } else {
                val code = reserveFreeCode(tx::get)
                tx.set(codeRef(code), mapOf(FIELD_UID to uid))
                tx.set(
                    userRef(uid),
                    mapOf(
                        FIELD_DISPLAY_NAME to displayName,
                        FIELD_FRIEND_CODE to code,
                        FIELD_CREATED_AT to FieldValue.serverTimestamp(),
                        FIELD_UPDATED_AT to FieldValue.serverTimestamp(),
                    ),
                )
                tx.set(profileRef(uid), profileData(displayName, code))
                code
            }
        }.await()
    }

    /** Sucht einen noch nicht vergebenen Code (alle Lesezugriffe vor den Schreibzugriffen). */
    private fun reserveFreeCode(read: (DocumentReference) -> DocumentSnapshot): String {
        repeat(CODE_ATTEMPTS) {
            val candidate = FriendCodes.generate()
            if (!read(codeRef(candidate)).exists()) return candidate
        }
        throw OnlineException(OnlineError.UNKNOWN)
    }

    private fun profileData(displayName: String, code: String) = mapOf(
        FIELD_DISPLAY_NAME to displayName,
        FIELD_FRIEND_CODE to code,
        FIELD_UPDATED_AT to FieldValue.serverTimestamp(),
    )

    override suspend fun uidForFriendCode(code: String): String? = firestoreCall {
        codeRef(code).get(Source.SERVER).await().getString(FIELD_UID)
    }

    override suspend fun publicProfile(uid: String): PublicProfile? = firestoreCall {
        val doc = profileRef(uid).get(Source.SERVER).await()
        val name = doc.getString(FIELD_DISPLAY_NAME)
        val code = doc.getString(FIELD_FRIEND_CODE)
        if (name != null && code != null) PublicProfile(uid, name, code) else null
    }

    override suspend fun deleteProfile(uid: String) = firestoreCall {
        db.runTransaction { tx ->
            val user = tx.get(userRef(uid))
            val code = user.getString(FIELD_FRIEND_CODE)
            if (code != null && tx.get(codeRef(code)).getString(FIELD_UID) == uid) {
                tx.delete(codeRef(code))
            }
            tx.delete(profileRef(uid))
            tx.delete(userRef(uid))
            Unit
        }.await()
        Unit
    }
}

/** [FriendsStore] auf Firestore. */
class FirestoreFriendsStore(private val firebase: LazyFirebase) : FriendsStore {

    private val db: FirebaseFirestore get() = firebase.firestore

    private fun friendshipRef(a: String, b: String) =
        db.collection(FRIENDSHIPS).document(FriendIds.friendship(a, b))

    private fun requestRef(from: String, to: String) =
        db.collection(FRIEND_REQUESTS).document(FriendIds.request(from, to))

    override suspend fun friendUids(uid: String): List<String> = firestoreCall {
        db.collection(FRIENDSHIPS).whereArrayContains(FIELD_MEMBERS, uid)
            .get(Source.SERVER).await()
            .documents.mapNotNull { doc ->
                @Suppress("UNCHECKED_CAST")
                (doc.get(FIELD_MEMBERS) as? List<String>)?.firstOrNull { it != uid }
            }
    }

    override suspend fun incomingRequestUids(uid: String): List<String> = firestoreCall {
        db.collection(FRIEND_REQUESTS).whereEqualTo(FIELD_TO, uid)
            .get(Source.SERVER).await()
            .documents.mapNotNull { it.getString(FIELD_FROM) }
    }

    override suspend fun outgoingRequestUids(uid: String): List<String> = firestoreCall {
        db.collection(FRIEND_REQUESTS).whereEqualTo(FIELD_FROM, uid)
            .get(Source.SERVER).await()
            .documents.mapNotNull { it.getString(FIELD_TO) }
    }

    override suspend fun areFriends(a: String, b: String): Boolean = firestoreCall {
        friendshipRef(a, b).get(Source.SERVER).await().exists()
    }

    override suspend fun requestExists(from: String, to: String): Boolean = firestoreCall {
        requestRef(from, to).get(Source.SERVER).await().exists()
    }

    override suspend fun createRequest(from: String, to: String) = firestoreCall {
        db.runTransaction { tx ->
            tx.set(
                requestRef(from, to),
                mapOf(
                    FIELD_FROM to from,
                    FIELD_TO to to,
                    FIELD_CREATED_AT to FieldValue.serverTimestamp(),
                ),
            )
            Unit
        }.await()
        Unit
    }

    override suspend fun acceptRequest(from: String, to: String) = firestoreCall {
        db.runTransaction { tx ->
            val request = tx.get(requestRef(from, to))
            if (!request.exists()) throw OnlineException(OnlineError.UNKNOWN)
            val reverse = tx.get(requestRef(to, from))
            tx.set(
                friendshipRef(from, to),
                mapOf(
                    FIELD_MEMBERS to listOf(from, to).sorted(),
                    FIELD_CREATED_AT to FieldValue.serverTimestamp(),
                ),
            )
            tx.delete(requestRef(from, to))
            if (reverse.exists()) tx.delete(requestRef(to, from))
            Unit
        }.await()
        Unit
    }

    override suspend fun deleteRequest(from: String, to: String) = firestoreCall {
        db.runTransaction { tx ->
            if (tx.get(requestRef(from, to)).exists()) tx.delete(requestRef(from, to))
            Unit
        }.await()
        Unit
    }

    override suspend fun removeFriendship(a: String, b: String) = firestoreCall {
        db.runTransaction { tx ->
            if (tx.get(friendshipRef(a, b)).exists()) tx.delete(friendshipRef(a, b))
            Unit
        }.await()
        Unit
    }

    override suspend fun deleteAllFor(uid: String) = firestoreCall {
        val refs = buildList {
            addAll(
                db.collection(FRIENDSHIPS).whereArrayContains(FIELD_MEMBERS, uid)
                    .get(Source.SERVER).await().documents.map { it.reference },
            )
            addAll(
                db.collection(FRIEND_REQUESTS).whereEqualTo(FIELD_FROM, uid)
                    .get(Source.SERVER).await().documents.map { it.reference },
            )
            addAll(
                db.collection(FRIEND_REQUESTS).whereEqualTo(FIELD_TO, uid)
                    .get(Source.SERVER).await().documents.map { it.reference },
            )
        }
        // Transaktion statt Batch: wird offline nicht in die Warteschlange gestellt.
        refs.chunked(MAX_WRITES_PER_TRANSACTION).forEach { chunk ->
            db.runTransaction { tx ->
                chunk.forEach { tx.delete(it) }
                Unit
            }.await()
        }
    }
}

/** Firestore erlaubt hoechstens 500 Schreibzugriffe je Transaktion. */
private const val MAX_WRITES_PER_TRANSACTION = 500

/**
 * [LeaderboardStore] auf Firestore (ADR-0046). Die globale Abfrage braucht den
 * Composite-Index aus `firestore.indexes.json`; Freunde werden per
 * Dokument-ID in `in`-Abfragen zu je [LEADERBOARD_IN_QUERY_CHUNK] geladen.
 */
class FirestoreLeaderboardStore(private val firebase: LazyFirebase) : LeaderboardStore {

    private val db: FirebaseFirestore get() = firebase.firestore

    private fun ref(uid: String) = db.collection(LEADERBOARD).document(uid)

    override suspend fun upsert(uid: String, stats: LeaderboardStats) = firestoreCall {
        val data = mapOf(
            LeaderboardFields.DISPLAY_NAME to stats.displayName,
            LeaderboardFields.THREE_DART_AVERAGE to stats.threeDartAverage,
            LeaderboardFields.X01_LEGS to stats.x01Legs.toLong(),
            LeaderboardFields.CHECKOUT_RATE to stats.checkoutRate,
            LeaderboardFields.FIRST_NINE_AVERAGE to stats.firstNineAverage,
            LeaderboardFields.UPDATED_AT to FieldValue.serverTimestamp(),
        )
        db.runTransaction { tx ->
            tx.set(ref(uid), data)
            Unit
        }.await()
        Unit
    }

    override suspend fun delete(uid: String) = firestoreCall {
        db.runTransaction { tx ->
            tx.delete(ref(uid))
            Unit
        }.await()
        Unit
    }

    override suspend fun top(minLegs: Int, limit: Int): List<LeaderboardEntry> = firestoreCall {
        db.collection(LEADERBOARD)
            .whereGreaterThanOrEqualTo(LeaderboardFields.X01_LEGS, minLegs.toLong())
            .orderBy(LeaderboardFields.THREE_DART_AVERAGE, Query.Direction.DESCENDING)
            // explizit = implizite Sortierung der Ungleichung; passt zum Index (beide DESC)
            .orderBy(LeaderboardFields.X01_LEGS, Query.Direction.DESCENDING)
            .limit(limit.toLong())
            .get(Source.SERVER).await()
            .documents.mapNotNull(::toEntry)
    }

    override suspend fun entriesFor(uids: List<String>): List<LeaderboardEntry> = firestoreCall {
        uids.distinct().chunked(LEADERBOARD_IN_QUERY_CHUNK).flatMap { chunk ->
            db.collection(LEADERBOARD)
                .whereIn(FieldPath.documentId(), chunk)
                .get(Source.SERVER).await()
                .documents.mapNotNull(::toEntry)
        }
    }

    private fun toEntry(doc: DocumentSnapshot): LeaderboardEntry? = leaderboardEntryOf(
        uid = doc.id,
        displayName = doc.getString(LeaderboardFields.DISPLAY_NAME),
        threeDartAverage = doc.getDouble(LeaderboardFields.THREE_DART_AVERAGE),
        x01Legs = doc.getLong(LeaderboardFields.X01_LEGS),
        checkoutRate = doc.getDouble(LeaderboardFields.CHECKOUT_RATE),
        firstNineAverage = doc.getDouble(LeaderboardFields.FIRST_NINE_AVERAGE),
    )
}
