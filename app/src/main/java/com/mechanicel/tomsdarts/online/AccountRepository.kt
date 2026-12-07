package com.mechanicel.tomsdarts.online

import com.mechanicel.tomsdarts.data.entity.Player
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/**
 * Konto-Repository der optionalen Online-Schicht (ADR-0023/0044). Verbindet den
 * lokalen Konto-Zustand ([AccountLocalStore]) mit Firebase Auth ([AuthGateway]).
 *
 * **Lazy / offline-first:** Das [AuthGateway] wird nur angefasst, wenn der Nutzer
 * sich aktiv anmeldet oder lokal bereits ein Konto gespeichert ist. Ohne Konto
 * bleibt die App frei von Firebase-Initialisierung und Netzwerkzugriffen.
 */
class AccountRepository(
    private val localStore: AccountLocalStore,
    private val authGateway: AuthGateway,
    private val cloudDataCleaner: CloudDataCleaner = CloudDataCleaner.NoCloudData,
    private val cloudProfileStore: CloudProfileStore? = null,
) {

    /** Lokal gespeichertes Konto oder `null` (abgemeldet). Rein lokal. */
    val account: Flow<LocalAccount?> = localStore.account

    /** Meldet mit einem Google-ID-Token bei Firebase an und speichert das Konto lokal. */
    suspend fun signIn(idToken: String): AccountUser {
        val user = authGateway.signInWithGoogle(idToken)
        localStore.saveAccount(user)
        return user
    }

    /**
     * Gleicht das lokale Konto mit der Firebase-Sitzung ab (z.B. nach einem
     * Backup-Restore ohne Firebase-Sitzung). Ohne lokales Konto passiert nichts -
     * Firebase wird dann bewusst nicht initialisiert.
     */
    suspend fun verifySession() {
        val local = localStore.account.first() ?: return
        if (authGateway.currentUser()?.uid != local.uid) localStore.clear(keepShareStats = true)
    }

    /**
     * Meldet ab: Firebase-Sitzung beenden, lokales Konto + Verknuepfung entfernen.
     * „Statistik teilen" bleibt fuer die UID gemerkt (rein lokal, kein Netz;
     * der Leaderboard-Eintrag bleibt bestehen, ADR-0046).
     */
    suspend fun signOut() {
        authGateway.signOut()
        localStore.clear(keepShareStats = true)
    }

    /**
     * Loescht das Konto in fester Reihenfolge: Re-Authentifizierung per
     * [freshIdToken] -> Cloud-Daten ([CloudDataCleaner]) -> Firebase-Nutzer ->
     * lokaler Konto-Zustand. Scheitert die Re-Authentifizierung, bleiben die
     * Cloud-Daten unangetastet. Lokale Spieler/Matches/Statistiken bleiben erhalten.
     */
    suspend fun deleteAccount(freshIdToken: String) {
        authGateway.reauthenticate(freshIdToken)
        val local = localStore.account.first()
        if (local != null) cloudDataCleaner.deleteCloudData(local.uid)
        authGateway.deleteCurrentUser()
        localStore.clear()
    }

    /**
     * Schreibt den Anzeigenamen ins Cloud-Profil (`users/{uid}` + `profiles/{uid}`,
     * ADR-0045) - nach dem Login bzw. wenn sich das verknuepfte Profil aendert.
     * Ohne lokales Konto oder ohne Cloud-Store passiert nichts.
     */
    suspend fun syncCloudProfile(displayName: String) {
        val store = cloudProfileStore ?: return
        val local = localStore.account.first() ?: return
        val name = cloudDisplayName(displayName)
        if (name.isNotEmpty()) store.upsertProfile(local.uid, name)
    }

    /** Verknuepft den lokalen Spieler [playerId] als „mein Profil" mit dem Konto. */
    suspend fun linkPlayer(playerId: Long) {
        localStore.linkPlayer(playerId)
    }
}

/**
 * Globaler Anzeigename des Kontos = Name des verknuepften lokalen Spielers
 * (ADR-0044). `null`, wenn keiner verknuepft ist oder der Spieler nicht mehr
 * existiert (z.B. lokal geloescht) - dann muss neu gewaehlt werden.
 */
fun resolveDisplayName(linkedPlayerId: Long?, players: List<Player>): String? =
    linkedPlayerId?.let { id -> players.firstOrNull { it.id == id }?.name }
