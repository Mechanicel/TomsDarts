package com.mechanicel.tomsdarts.online

import androidx.credentials.CustomCredential
import androidx.credentials.PasswordCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Tests der SDK-nahen Abbildungen (ADR-0044): Firebase-Ausnahmen ->
 * [OnlineError] und Credential-Manager-Ergebnis -> [GoogleIdTokenResult].
 * Robolectric wegen der Bundle-basierten Credentials; Firebase wird dabei nicht
 * initialisiert.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OnlineMappingTest {

    @Test
    fun firestoreFehler() {
        assertEquals(
            OnlineError.NETWORK,
            mapFirebaseError(FirebaseFirestoreException("offline", FirebaseFirestoreException.Code.UNAVAILABLE)),
        )
        assertEquals(
            OnlineError.NETWORK,
            mapFirebaseError(FirebaseFirestoreException("lahm", FirebaseFirestoreException.Code.DEADLINE_EXCEEDED)),
        )
        assertEquals(
            OnlineError.UNKNOWN,
            mapFirebaseError(FirebaseFirestoreException("rules", FirebaseFirestoreException.Code.PERMISSION_DENIED)),
        )
    }

    @Test
    fun netzwerkfehler() {
        assertEquals(OnlineError.NETWORK, mapFirebaseError(FirebaseNetworkException("offline")))
    }

    @Test
    fun ungueltigerNutzer() {
        assertEquals(
            OnlineError.ACCOUNT_INVALID,
            mapFirebaseError(FirebaseAuthInvalidUserException("ERROR_USER_DISABLED", "gesperrt")),
        )
    }

    @Test
    fun sonstigeFehlerSindUnknown() {
        assertEquals(OnlineError.UNKNOWN, mapFirebaseError(IllegalStateException("x")))
    }

    @Test
    fun googleIdTokenWirdGelesen() {
        val google = GoogleIdTokenCredential.Builder()
            .setId("tom@example.com")
            .setIdToken("id-token")
            .build()
        val credential = CustomCredential(GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL, google.data)

        assertEquals(GoogleIdTokenResult.Success("id-token"), parseGoogleIdToken(credential))
    }

    @Test
    fun fremderCustomTypIstFailure() {
        val credential = CustomCredential("fremder.typ", android.os.Bundle())

        assertEquals(GoogleIdTokenResult.Failure, parseGoogleIdToken(credential))
    }

    @Test
    fun passwortCredentialIstFailure() {
        assertEquals(GoogleIdTokenResult.Failure, parseGoogleIdToken(PasswordCredential("tom", "geheim")))
    }

    @Test
    fun unlesbaresGoogleTokenIstFailure() {
        val credential = CustomCredential(
            GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL,
            android.os.Bundle(),
        )

        assertEquals(GoogleIdTokenResult.Failure, parseGoogleIdToken(credential))
    }
}
