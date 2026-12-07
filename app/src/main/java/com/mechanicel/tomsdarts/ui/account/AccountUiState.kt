package com.mechanicel.tomsdarts.ui.account

import com.mechanicel.tomsdarts.data.entity.Player

/** UI-Zustand des Konto-Bildschirms (ADR-0044). */
sealed interface AccountUiState {

    /** Lokaler Konto-Zustand noch nicht gelesen: leere Flaeche. */
    data object Loading : AccountUiState

    /**
     * Nicht angemeldet: Erklaerung + Button „Mit Google anmelden".
     *
     * @param busy Anmeldung laeuft (Button gesperrt, Fortschritt sichtbar).
     */
    data class SignedOut(val busy: Boolean = false) : AccountUiState

    /**
     * Angemeldet.
     *
     * @param email E-Mail des Google-Kontos (falls bekannt).
     * @param players Lokale Spieler zur Auswahl als „mein Profil".
     * @param linkedPlayerId Verknuepfter Spieler; `null`, wenn keiner gewaehlt ist
     *   oder der gewaehlte nicht mehr existiert.
     * @param displayName Globaler Anzeigename (= Name des verknuepften Spielers).
     * @param busy Abmelden/Loeschen laeuft (Aktionen gesperrt).
     * @param shareStats „Statistik teilen" ist an (ADR-0046).
     */
    data class SignedIn(
        val email: String?,
        val players: List<Player>,
        val linkedPlayerId: Long?,
        val displayName: String?,
        val busy: Boolean = false,
        val shareStats: Boolean = false,
    ) : AccountUiState
}

/** Einmalige Meldungen des Konto-Bildschirms (Snackbar). */
enum class AccountMessage {
    SIGN_IN_FAILED,
    NO_GOOGLE_ACCOUNT,
    NETWORK_ERROR,
    SIGN_OUT_FAILED,
    DELETE_FAILED,
    ACCOUNT_DELETED,
    LINK_FAILED,

    /** Statistik geteilt (hochgeladen). */
    SHARE_UPLOADED,

    /** Teilen ist an, Upload aber offline gescheitert - folgt beim naechsten Mal. */
    SHARE_PENDING,

    /** Upload aus sonstigem Grund gescheitert (Teilen bleibt an). */
    SHARE_FAILED,

    /** Eintrag konnte nicht entfernt werden (Teilen bleibt an). */
    UNSHARE_FAILED,

    /** UMP verlangt fuer diesen Nutzer keine Werbe-Datenschutz-Optionen (ADR-0047). */
    AD_PRIVACY_NOT_REQUIRED,

    /** Werbe-Datenschutz-Optionen konnten nicht geladen werden (z.B. offline). */
    AD_PRIVACY_FAILED,
}
