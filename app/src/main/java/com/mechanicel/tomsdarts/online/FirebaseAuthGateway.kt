package com.mechanicel.tomsdarts.online

import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * [AuthGateway] auf Basis von Firebase Auth (ADR-0044).
 *
 * **Lazy:** Der automatische `FirebaseInitProvider` ist im Manifest entfernt.
 * `FirebaseApp` wird erst beim ersten Zugriff auf [auth] initialisiert - also
 * erst, wenn der Nutzer sich aktiv anmeldet bzw. bereits angemeldet war. Reine
 * Offline-Nutzer loesen damit nie eine Firebase-Initialisierung aus.
 */
class FirebaseAuthGateway(private val firebase: LazyFirebase) : AuthGateway {

    /** Erst beim ersten Zugriff aufgebaut (siehe [LazyFirebase]). */
    private val auth: FirebaseAuth get() = firebase.auth

    override fun currentUser(): AccountUser? =
        auth.currentUser?.let { AccountUser(uid = it.uid, email = it.email) }

    override suspend fun signInWithGoogle(idToken: String): AccountUser = mapErrors {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val user = auth.signInWithCredential(credential).await().user
            ?: throw OnlineException(OnlineError.UNKNOWN)
        AccountUser(uid = user.uid, email = user.email)
    }

    override suspend fun signOut() = mapErrors {
        auth.signOut()
    }

    override suspend fun reauthenticate(freshIdToken: String) = mapErrors {
        val user = auth.currentUser ?: throw OnlineException(OnlineError.ACCOUNT_INVALID)
        user.reauthenticate(GoogleAuthProvider.getCredential(freshIdToken, null)).await()
        Unit
    }

    override suspend fun deleteCurrentUser() = mapErrors {
        val user = auth.currentUser ?: throw OnlineException(OnlineError.ACCOUNT_INVALID)
        user.delete().await()
        Unit
    }

    /** Uebersetzt Firebase-Ausnahmen in [OnlineException]; Abbruch bleibt Abbruch. */
    private inline fun <T> mapErrors(block: () -> T): T =
        try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (online: OnlineException) {
            throw online
        } catch (error: Exception) {
            throw OnlineException(mapFirebaseError(error), error)
        }
}

/** Ordnet eine (Firebase-)Ausnahme der fachlichen [OnlineError]-Art zu. */
internal fun mapFirebaseError(error: Throwable): OnlineError = when (error) {
    is FirebaseNetworkException -> OnlineError.NETWORK
    is FirebaseAuthInvalidUserException -> OnlineError.ACCOUNT_INVALID
    is FirebaseFirestoreException -> when (error.code) {
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> OnlineError.NETWORK
        else -> OnlineError.UNKNOWN
    }
    is FirebaseException -> OnlineError.UNKNOWN
    else -> OnlineError.UNKNOWN
}
