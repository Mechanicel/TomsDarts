package com.mechanicel.tomsdarts.online

/**
 * Schmale Abstraktion ueber Firebase Auth (ADR-0044). Die App kennt nur dieses
 * Interface; die Firebase-Implementierung ist [FirebaseAuthGateway], Tests nutzen
 * Fakes. Fehler werden als [OnlineException] geworfen.
 *
 * Implementierungen duerfen Firebase erst beim ersten Methodenaufruf
 * initialisieren (lazy): Das Erzeugen eines Gateways darf keine Netzwerk- oder
 * Firebase-Initialisierung ausloesen.
 */
interface AuthGateway {

    /** Aktuell bei Firebase angemeldeter Nutzer oder `null` (rein lokal, kein Netz). */
    fun currentUser(): AccountUser?

    /** Meldet mit einem Google-ID-Token bei Firebase an. */
    suspend fun signInWithGoogle(idToken: String): AccountUser

    /** Meldet den aktuellen Nutzer ab (lokal, Firebase loescht nur die Sitzung). */
    suspend fun signOut()

    /**
     * Re-authentifiziert den aktuellen Nutzer mit einem frischen Google-ID-Token.
     * Firebase verlangt das vor dem Loeschen; muss vor [deleteCurrentUser] laufen.
     */
    suspend fun reauthenticate(freshIdToken: String)

    /** Loescht den aktuellen Firebase-Nutzer (nach [reauthenticate]). */
    suspend fun deleteCurrentUser()
}

/**
 * Loescht die Cloud-Daten eines Kontos (Firestore-Dokumente, Freunde,
 * Leaderboard-Eintraege), bevor der Auth-Nutzer geloescht wird.
 *
 * Echte Implementierung: [CloudAccountCleaner] (ADR-0045); [NoCloudData] fuer
 * Tests ohne Cloud-Daten.
 */
fun interface CloudDataCleaner {
    suspend fun deleteCloudData(uid: String)

    companion object {
        /** Ohne Cloud-Daten gibt es nichts zu loeschen. */
        val NoCloudData = CloudDataCleaner { }
    }
}
