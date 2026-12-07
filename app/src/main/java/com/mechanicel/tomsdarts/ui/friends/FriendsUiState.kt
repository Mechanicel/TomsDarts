package com.mechanicel.tomsdarts.ui.friends

import com.mechanicel.tomsdarts.online.FriendEntry

/** UI-Zustand des Freunde-Bildschirms (ADR-0045). */
sealed interface FriendsUiState {

    /** Laedt (Profil sicherstellen, Freunde und Anfragen holen). */
    data object Loading : FriendsUiState

    /** Kein Konto angemeldet (Screen ist nur angemeldet erreichbar - Absicherung). */
    data object SignedOut : FriendsUiState

    /** Angemeldet, aber noch kein lokaler Spieler als „mein Profil" gewaehlt. */
    data object NeedsProfile : FriendsUiState

    /**
     * Laden fehlgeschlagen.
     *
     * @param offline `true` bei fehlender Verbindung (eigene, klare Meldung).
     */
    data class Error(val offline: Boolean) : FriendsUiState

    /**
     * Geladen.
     *
     * @param ownFriendCode Eigener Freundescode (unformatiert).
     * @param busy Eine Aktion laeuft (Aktionen gesperrt).
     */
    data class Content(
        val ownFriendCode: String,
        val friends: List<FriendEntry>,
        val incoming: List<FriendEntry>,
        val outgoing: List<FriendEntry>,
        val busy: Boolean = false,
    ) : FriendsUiState
}

/** Einmalige Meldungen des Freunde-Bildschirms (Snackbar). */
enum class FriendsMessage {
    REQUEST_SENT,
    NOW_FRIENDS,
    INVALID_CODE,
    UNKNOWN_CODE,
    OWN_CODE,
    ALREADY_FRIENDS,
    ALREADY_SENT,
    ACCEPTED,
    DECLINED,
    CANCELLED,
    REMOVED,
    NETWORK_ERROR,
    ACTION_FAILED,
}
