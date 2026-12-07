package com.mechanicel.tomsdarts.online

import com.mechanicel.tomsdarts.analytics.X01Metrics

/*
 * SDK-freie Modelle und Regeln des Leaderboards (ADR-0046). Firestore-Impl:
 * [FirestoreLeaderboardStore]; Fachlogik: [LeaderboardRepository].
 */

/** Ab so vielen beendeten X01-Legs wird ein Eintrag gerankt (ADR-0046). */
const val LEADERBOARD_MIN_LEGS = 10

/** Groesse des globalen Leaderboards (Top-N). */
const val LEADERBOARD_LIMIT = 100

/** Maximale Anzahl Dokument-IDs je `in`-Abfrage der Freunde-Ansicht. */
const val LEADERBOARD_IN_QUERY_CHUNK = 10

/** Obergrenze des 3-Dart-Averages (3 x T20), wie in `firestore.rules`. */
const val MAX_THREE_DART_AVERAGE = 180.0

/** Feldnamen von `leaderboard/{uid}` - identisch zu `firestore.rules`. */
object LeaderboardFields {
    const val DISPLAY_NAME = "displayName"
    const val THREE_DART_AVERAGE = "x01ThreeDartAverage"
    const val X01_LEGS = "x01Legs"
    const val CHECKOUT_RATE = "checkoutRate"
    const val FIRST_NINE_AVERAGE = "first9Average"
    const val UPDATED_AT = "updatedAt"
}

/**
 * Selbst gemeldete X01-Kennzahlen eines Nutzers (`leaderboard/{uid}`).
 *
 * @param threeDartAverage Gerankter 3-Dart-Average (0..180).
 * @param x01Legs Anzahl beendeter X01-Legs, aus denen die Werte stammen.
 * @param checkoutRate Checkout-Quote 0..1 (nur angezeigt), `null` ohne Versuche.
 * @param firstNineAverage First-9-Average (optional), `null` ohne Darts.
 */
data class LeaderboardStats(
    val displayName: String,
    val threeDartAverage: Double,
    val x01Legs: Int,
    val checkoutRate: Double?,
    val firstNineAverage: Double?,
)

/** Ein Leaderboard-Eintrag mit der [uid] des Nutzers. */
data class LeaderboardEntry(
    val uid: String,
    val stats: LeaderboardStats,
)

/**
 * Eine angezeigte Zeile.
 *
 * @param rank Platz ab 1; `null`, wenn der Eintrag unter [LEADERBOARD_MIN_LEGS]
 *   liegt (nur in der Freunde-Ansicht, ausgegraut).
 * @param isSelf Eigener Eintrag (hervorgehoben).
 */
data class LeaderboardRow(
    val rank: Int?,
    val entry: LeaderboardEntry,
    val isSelf: Boolean,
)

/** Leaderboard-Dokumente (`leaderboard/{uid}`), siehe ADR-0046. */
interface LeaderboardStore {

    /** Schreibt die eigenen Kennzahlen nach `leaderboard/{uid}` (`updatedAt` = Serverzeit). */
    suspend fun upsert(uid: String, stats: LeaderboardStats)

    /** Loescht `leaderboard/{uid}` (auch, wenn es nicht existiert). */
    suspend fun delete(uid: String)

    /** Top [limit] mit mindestens [minLegs] Legs, absteigend nach 3-Dart-Average. */
    suspend fun top(minLegs: Int, limit: Int): List<LeaderboardEntry>

    /** Eintraege zu [uids] (fehlende Dokumente werden ausgelassen), unsortiert. */
    suspend fun entriesFor(uids: List<String>): List<LeaderboardEntry>
}

/**
 * Bildet die lokal berechneten [X01Metrics] (ADR-0035) auf die Upload-Werte ab.
 * Fehlende Averages (keine Darts) werden 0; Werte werden defensiv auf die von
 * den Rules erlaubten Bereiche begrenzt.
 */
fun leaderboardStats(displayName: String, metrics: X01Metrics): LeaderboardStats =
    LeaderboardStats(
        displayName = cloudDisplayName(displayName),
        threeDartAverage = (metrics.threeDartAverage ?: 0.0).coerceIn(0.0, MAX_THREE_DART_AVERAGE),
        x01Legs = metrics.legsPlayed.coerceAtLeast(0),
        checkoutRate = metrics.checkoutRate?.coerceIn(0.0, 1.0),
        firstNineAverage = metrics.firstNineAverage?.coerceIn(0.0, MAX_THREE_DART_AVERAGE),
    )

/**
 * Baut einen Eintrag aus gelesenen Dokumentfeldern; `null`, wenn Pflichtfelder
 * fehlen oder ungueltig sind (fremde/kaputte Dokumente werden ignoriert).
 */
fun leaderboardEntryOf(
    uid: String,
    displayName: String?,
    threeDartAverage: Double?,
    x01Legs: Long?,
    checkoutRate: Double?,
    firstNineAverage: Double?,
): LeaderboardEntry? {
    if (displayName.isNullOrBlank() || threeDartAverage == null || x01Legs == null) return null
    if (threeDartAverage.isNaN() || x01Legs < 0) return null
    return LeaderboardEntry(
        uid = uid,
        stats = LeaderboardStats(
            displayName = displayName,
            threeDartAverage = threeDartAverage,
            x01Legs = x01Legs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            checkoutRate = checkoutRate,
            firstNineAverage = firstNineAverage,
        ),
    )
}

/**
 * Sortiert und rankt [entries]: Eintraege mit mindestens [minLegs] Legs
 * absteigend nach 3-Dart-Average (Gleichstand: mehr Legs, dann Name) mit
 * fortlaufendem Platz; darunter die noch nicht gewerteten Eintraege ohne Platz.
 * Doppelte UIDs werden nur einmal gezeigt.
 */
fun rankLeaderboard(
    entries: List<LeaderboardEntry>,
    ownUid: String?,
    minLegs: Int = LEADERBOARD_MIN_LEGS,
): List<LeaderboardRow> {
    val order = compareByDescending<LeaderboardEntry> { it.stats.threeDartAverage }
        .thenByDescending { it.stats.x01Legs }
        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.stats.displayName }
        .thenBy { it.uid }
    val (qualified, below) = entries.distinctBy { it.uid }.partition { it.stats.x01Legs >= minLegs }
    return qualified.sortedWith(order).mapIndexed { index, entry ->
        LeaderboardRow(rank = index + 1, entry = entry, isSelf = entry.uid == ownUid)
    } + below.sortedWith(order).map { entry ->
        LeaderboardRow(rank = null, entry = entry, isSelf = entry.uid == ownUid)
    }
}
