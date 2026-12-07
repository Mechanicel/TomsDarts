package com.mechanicel.tomsdarts.online

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import kotlinx.coroutines.CancellationException

/**
 * Liefert ein Google-ID-Token fuer Firebase Auth (ADR-0044). Abstraktion ueber
 * den Android Credential Manager, damit ViewModels ohne SDK testbar bleiben.
 */
interface GoogleIdTokenSource {

    /**
     * Oeffnet die Google-Kontoauswahl und liefert das Ergebnis. Der Credential
     * Manager braucht dafuer einen **Activity**-Context ([activityContext]); er
     * wird nur fuer die Dauer der Anfrage verwendet und nicht gespeichert.
     */
    suspend fun requestIdToken(activityContext: Context): GoogleIdTokenResult

    /**
     * Vergisst die zuletzt gewaehlte Anmeldung (nach Logout), damit beim
     * naechsten Login wieder die Kontoauswahl erscheint. Best effort.
     */
    suspend fun clearCredentialState()
}

/**
 * [GoogleIdTokenSource] ueber den Credential Manager mit
 * [GetSignInWithGoogleOption] (expliziter Button „Mit Google anmelden").
 *
 * @param serverClientId Web-Client-ID (`client_type` 3 aus
 *   `google-services.json`, generiert als `R.string.default_web_client_id`) -
 *   nicht die Android-Client-ID.
 */
class CredentialManagerGoogleIdTokenSource(
    context: Context,
    private val serverClientId: String,
) : GoogleIdTokenSource {

    private val appContext: Context = context.applicationContext

    override suspend fun requestIdToken(activityContext: Context): GoogleIdTokenResult {
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(GetSignInWithGoogleOption.Builder(serverClientId).build())
            .build()
        return try {
            val response = CredentialManager.create(activityContext)
                .getCredential(activityContext, request)
            parseGoogleIdToken(response.credential)
        } catch (cancellation: GetCredentialCancellationException) {
            GoogleIdTokenResult.Cancelled
        } catch (noCredential: NoCredentialException) {
            GoogleIdTokenResult.NoCredential
        } catch (error: GetCredentialException) {
            GoogleIdTokenResult.Failure
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (unexpected: Exception) {
            // z.B. SecurityException/IllegalStateException aus Play-Diensten: kein Absturz.
            GoogleIdTokenResult.Failure
        }
    }

    override suspend fun clearCredentialState() {
        try {
            CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (ignored: Exception) {
            // Best effort: der Logout bei Firebase ist bereits erfolgt.
        }
    }
}

/**
 * Liest das Google-ID-Token aus einem Credential-Manager-Ergebnis; alles andere
 * als ein Google-ID-Token-Credential ist ein [GoogleIdTokenResult.Failure].
 */
internal fun parseGoogleIdToken(credential: Credential): GoogleIdTokenResult {
    if (credential !is CustomCredential ||
        credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
        return GoogleIdTokenResult.Failure
    }
    return try {
        GoogleIdTokenResult.Success(GoogleIdTokenCredential.createFrom(credential.data).idToken)
    } catch (parsing: GoogleIdTokenParsingException) {
        GoogleIdTokenResult.Failure
    }
}
