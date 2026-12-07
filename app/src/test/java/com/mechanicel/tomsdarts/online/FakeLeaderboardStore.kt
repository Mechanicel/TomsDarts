package com.mechanicel.tomsdarts.online

/**
 * In-Memory-Fake von `leaderboard/{uid}` (ADR-0046). [failure] laesst jeden
 * Aufruf scheitern (z.B. offline); [calls] protokolliert alle Aufrufe.
 */
class FakeLeaderboardStore : LeaderboardStore {
    val calls = mutableListOf<String>()
    var failure: OnlineException? = null

    /** Nur [upsert] scheitert (Rest laeuft normal). */
    var upsertFailure: OnlineException? = null

    /** Haelt [upsert] an, bis das Deferred erfuellt ist (Nebenlaeufigkeit pruefen). */
    var upsertGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
    val docs = linkedMapOf<String, LeaderboardStats>()

    /** Groessen der `in`-Abfragen von [entriesFor] (Chunking pruefen). */
    val inQuerySizes = mutableListOf<Int>()

    private fun call(name: String) {
        calls += name
        failure?.let { throw it }
    }

    override suspend fun upsert(uid: String, stats: LeaderboardStats) {
        call("upsert:$uid")
        upsertFailure?.let { throw it }
        upsertGate?.await()
        docs[uid] = stats
    }

    override suspend fun delete(uid: String) {
        call("delete:$uid")
        docs.remove(uid)
    }

    override suspend fun top(minLegs: Int, limit: Int): List<LeaderboardEntry> {
        call("top:$minLegs:$limit")
        return docs.filterValues { it.x01Legs >= minLegs }
            .map { (uid, stats) -> LeaderboardEntry(uid, stats) }
            .sortedByDescending { it.stats.threeDartAverage }
            .take(limit)
    }

    override suspend fun entriesFor(uids: List<String>): List<LeaderboardEntry> {
        call("entries:${uids.size}")
        uids.chunked(LEADERBOARD_IN_QUERY_CHUNK).forEach { inQuerySizes += it.size }
        return uids.mapNotNull { uid -> docs[uid]?.let { LeaderboardEntry(uid, it) } }
    }
}

/** Kennzahlen fuer Tests. */
fun testStats(name: String, average: Double, legs: Int, checkout: Double? = null) =
    LeaderboardStats(name, average, legs, checkout, null)
