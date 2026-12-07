package com.mechanicel.tomsdarts.ui.leaderboard

import com.mechanicel.tomsdarts.online.LeaderboardRow

/** Ansicht des Leaderboards (ADR-0046). */
enum class LeaderboardTab {
    /** Globale Top-Liste. */
    ALL,

    /** Eigene Freunde + man selbst. */
    FRIENDS,
}

/** UI-Zustand des Leaderboard-Bildschirms (ADR-0046). */
sealed interface LeaderboardUiState {

    /** Laedt die gewaehlte Ansicht. */
    data object Loading : LeaderboardUiState

    /** Kein Konto angemeldet (Screen ist nur angemeldet erreichbar - Absicherung). */
    data object SignedOut : LeaderboardUiState

    /**
     * Laden fehlgeschlagen.
     *
     * @param offline `true` bei fehlender Verbindung (eigene, klare Meldung).
     */
    data class Error(val offline: Boolean) : LeaderboardUiState

    /**
     * Geladen; [rows] leer = noch keine Eintraege.
     *
     * @param busy Neu laden bzw. Teilen-Einschalten laeuft.
     */
    data class Content(
        val rows: List<LeaderboardRow>,
        val busy: Boolean = false,
    ) : LeaderboardUiState
}

/** Einmalige Meldungen des Leaderboards (Snackbar). */
enum class LeaderboardMessage {
    /** Statistik geteilt. */
    SHARED,

    /** Teilen ist an, Upload offline gescheitert - folgt beim naechsten Mal. */
    SHARE_PENDING,

    /** Upload aus sonstigem Grund gescheitert. */
    SHARE_FAILED,

    /** Zum Teilen muss zuerst im Konto ein Profil gewaehlt werden. */
    NEEDS_PROFILE,

    /** Neu laden ohne Verbindung (geladene Liste bleibt stehen). */
    NETWORK_ERROR,

    /** Neu laden aus sonstigem Grund gescheitert. */
    LOAD_FAILED,
}
