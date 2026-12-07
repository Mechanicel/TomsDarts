package com.mechanicel.tomsdarts.online

/**
 * Angemeldeter Firebase-Nutzer, wie ihn das [AuthGateway] liefert (ADR-0044).
 * Bewusst ohne Firebase-Typen, damit ViewModels und Tests SDK-frei bleiben.
 *
 * @param uid Firebase-User-ID (stabil je Google-Konto).
 * @param email E-Mail des Google-Kontos, falls von Google geliefert.
 */
data class AccountUser(
    val uid: String,
    val email: String?,
)

/**
 * Lokal gespeicherter Konto-Zustand (DataStore, ADR-0044). Existiert nur nach
 * einem aktiven Login; ohne ihn wird Firebase nie angefasst (lazy, offline-first).
 *
 * @param uid Firebase-User-ID des angemeldeten Kontos.
 * @param email E-Mail des Kontos (nur Anzeige).
 * @param linkedPlayerId ID des lokalen Spielers, der als „mein Profil" mit dem
 *   Konto verknuepft ist; `null` = noch keiner gewaehlt.
 * @param shareStats „Statistik teilen" ist fuer dieses Konto an (ADR-0046).
 */
data class LocalAccount(
    val uid: String,
    val email: String?,
    val linkedPlayerId: Long? = null,
    val shareStats: Boolean = false,
)

/** Fachliche Fehlerart der Online-Schicht (SDK-unabhaengig, fuer UI-Meldungen). */
enum class OnlineError {
    /** Keine bzw. abgebrochene Netzwerkverbindung. */
    NETWORK,

    /** Konto existiert nicht mehr oder ist gesperrt. */
    ACCOUNT_INVALID,

    /** Firebase ist im Build nicht konfiguriert (fehlende google-services-Ressourcen). */
    NOT_CONFIGURED,

    /** Sonstiger Fehler. */
    UNKNOWN,
}

/** Von der Online-Schicht geworfener Fehler mit fachlicher [error]-Art. */
class OnlineException(
    val error: OnlineError,
    cause: Throwable? = null,
) : Exception("Online-Fehler: $error", cause)

/** Ergebnis einer Google-ID-Token-Anfrage ueber den Credential Manager. */
sealed interface GoogleIdTokenResult {

    /** Nutzer hat ein Google-Konto gewaehlt; [idToken] geht an Firebase Auth. */
    data class Success(val idToken: String) : GoogleIdTokenResult

    /** Nutzer hat die Auswahl abgebrochen (kein Fehler, keine Meldung). */
    data object Cancelled : GoogleIdTokenResult

    /** Kein Google-Konto auf dem Geraet verfuegbar. */
    data object NoCredential : GoogleIdTokenResult

    /** Sonstiger Fehler (z.B. Play-Dienste fehlen, Token unlesbar). */
    data object Failure : GoogleIdTokenResult
}
