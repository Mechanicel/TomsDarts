package com.mechanicel.tomsdarts.online

import com.mechanicel.tomsdarts.analytics.AnalyticsLeg
import com.mechanicel.tomsdarts.analytics.computeX01Metrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Liefert die lokalen X01-Legs eines Spielers (Room, ADR-0034). */
fun interface X01LegsSource {
    suspend fun x01Legs(playerId: Long): List<AnalyticsLeg>
}

/** Liefert den Namen des lokalen Spielers [playerId] oder `null`, wenn es ihn nicht gibt. */
fun interface PlayerNameSource {
    suspend fun playerName(playerId: Long): String?
}

/** Ergebnis von [LeaderboardRepository.uploadIfEnabled]. */
enum class UploadResult {
    /** Kennzahlen hochgeladen. */
    UPLOADED,

    /** Kein Konto angemeldet - nichts passiert, kein Netz. */
    SIGNED_OUT,

    /** „Statistik teilen" ist aus - nichts passiert, kein Netz. */
    DISABLED,

    /** Kein (existierender) lokaler Spieler verknuepft - nichts passiert, kein Netz. */
    NO_PROFILE,
}

/**
 * Fachlogik von Stats-Upload und Leaderboard (ADR-0046), rein Kotlin und mit
 * Fakes testbar.
 *
 * **Gate:** Ohne lokales Konto bzw. bei ausgeschaltetem „Statistik teilen"
 * wird kein Store angefasst (kein Firebase, kein Netz). Upload und Ein-/
 * Ausschalten laufen unter einem [Mutex], damit ein verspaeteter Upload einen
 * gerade geloeschten Eintrag nicht wieder anlegt.
 */
class LeaderboardRepository(
    private val localStore: AccountLocalStore,
    private val playerNames: PlayerNameSource,
    private val legsSource: X01LegsSource,
    private val leaderboardStore: LeaderboardStore,
    private val friendsStore: FriendsStore,
) : LeaderboardEntryCleaner {

    private val mutex = Mutex()

    /**
     * Schaltet „Statistik teilen" ein (lokal merken, dann hochladen) bzw. aus
     * (erst `leaderboard/{uid}` loeschen, dann lokal ausschalten). Ohne Konto
     * passiert nichts; ohne verknuepften Spieler bleibt der Schalter aus.
     *
     * Einschalten: Scheitert der Upload ([OnlineException]), bleibt der Schalter
     * an - der naechste Trigger laedt nach. Ausschalten: Scheitert das Loeschen,
     * bleibt der Schalter an (er zeigt immer, ob ein Eintrag bestehen kann).
     *
     * @return beim Einschalten das [UploadResult], beim Ausschalten `null`;
     *   ohne Konto [UploadResult.SIGNED_OUT].
     */
    suspend fun setShareStats(enabled: Boolean): UploadResult? = mutex.withLock {
        val account = localStore.account.first() ?: return@withLock UploadResult.SIGNED_OUT
        if (enabled) {
            val profile = resolveProfile(account.linkedPlayerId) ?: return@withLock UploadResult.NO_PROFILE
            localStore.setShareStats(true)
            upload(account.uid, profile)
        } else {
            leaderboardStore.delete(account.uid)
            localStore.setShareStats(false)
            null
        }
    }

    /**
     * Laedt die aktuellen X01-Kennzahlen des verknuepften Spielers hoch - nur mit
     * Konto, eingeschaltetem „Statistik teilen" und verknuepftem Spieler.
     * Cloud-Fehler werden als [OnlineException] durchgereicht.
     */
    suspend fun uploadIfEnabled(): UploadResult = mutex.withLock {
        val account = localStore.account.first() ?: return@withLock UploadResult.SIGNED_OUT
        if (!account.shareStats) return@withLock UploadResult.DISABLED
        val profile = resolveProfile(account.linkedPlayerId) ?: return@withLock UploadResult.NO_PROFILE
        upload(account.uid, profile)
    }

    /** Verknuepfter Spieler + Anzeigename oder `null` (keiner bzw. geloescht). */
    private suspend fun resolveProfile(linkedPlayerId: Long?): Pair<Long, String>? {
        val playerId = linkedPlayerId ?: return null
        val name = playerNames.playerName(playerId)?.let(::cloudDisplayName)
        return if (name.isNullOrEmpty()) null else playerId to name
    }

    private suspend fun upload(uid: String, profile: Pair<Long, String>): UploadResult {
        val (playerId, name) = profile
        val metrics = computeX01Metrics(legsSource.x01Legs(playerId), playerId)
        leaderboardStore.upsert(uid, leaderboardStats(name, metrics))
        return UploadResult.UPLOADED
    }

    /**
     * Konto loeschen (ADR-0046): unter dem [Mutex] erst „Statistik teilen" lokal
     * aus, dann `leaderboard/{uid}` loeschen - ein laufender Auto-Upload ist dann
     * fertig, ein spaeterer sieht den Schalter aus und legt nichts neu an.
     * Scheitert das Loeschen, wird der Schalter wiederhergestellt.
     */
    override suspend fun deleteEntryForAccountDeletion(uid: String) = mutex.withLock {
        val wasSharing = localStore.account.first()?.shareStats == true
        localStore.setShareStats(false)
        try {
            leaderboardStore.delete(uid)
        } catch (error: Exception) {
            if (wasSharing) localStore.setShareStats(true)
            throw error
        }
    }

    /** Globales Leaderboard: Top [LEADERBOARD_LIMIT] ab [LEADERBOARD_MIN_LEGS] Legs. */
    suspend fun loadGlobal(ownUid: String): List<LeaderboardRow> =
        rankLeaderboard(leaderboardStore.top(LEADERBOARD_MIN_LEGS, LEADERBOARD_LIMIT), ownUid)

    /**
     * Freunde-Leaderboard: eigene Freunde + man selbst, per Dokument-ID geladen und
     * lokal gerankt; Eintraege unter [LEADERBOARD_MIN_LEGS] folgen ohne Platz.
     */
    suspend fun loadFriends(ownUid: String): List<LeaderboardRow> {
        val uids = (friendsStore.friendUids(ownUid) + ownUid).distinct()
        return rankLeaderboard(leaderboardStore.entriesFor(uids), ownUid)
    }
}

/** Hook des Spiels: ein Match ist fertig persistiert (ADR-0046). */
fun interface MatchFinishedListener {

    /** Darf nie werfen und nie blockieren. */
    fun onMatchFinished()

    companion object {
        /** Kein Hook (Tests, Modi ohne Leaderboard-Bezug). */
        val NONE = MatchFinishedListener {}
    }
}

/**
 * Laedt nach einem beendeten Match still im Hintergrund hoch (best effort): im
 * App-weiten [scope], damit das Verlassen des Spiel-Screens den Upload nicht
 * abbricht. Fehler (offline usw.) werden verschluckt - das Offline-Spiel bleibt
 * unberuehrt. Ohne Konto bzw. bei ausgeschaltetem Schalter gibt es kein Netz
 * ([LeaderboardRepository.uploadIfEnabled]).
 */
class LeaderboardAutoUpload(
    private val repository: LeaderboardRepository,
    private val scope: CoroutineScope,
) : MatchFinishedListener {

    override fun onMatchFinished() {
        launchUpload()
    }

    /** Startet den Upload und liefert den Job (fuer Tests). */
    internal fun launchUpload(): Job = scope.launch {
        try {
            repository.uploadIfEnabled()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            // best effort: naechster Trigger (Match, Leaderboard oeffnen) laedt nach
        }
    }
}
