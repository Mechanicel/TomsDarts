package com.mechanicel.tomsdarts.online

import com.mechanicel.tomsdarts.analytics.AnalyticsDart
import com.mechanicel.tomsdarts.analytics.AnalyticsLeg
import com.mechanicel.tomsdarts.analytics.AnalyticsVisit
import com.mechanicel.tomsdarts.analytics.X01Metrics
import com.mechanicel.tomsdarts.analytics.computeX01Metrics
import com.mechanicel.tomsdarts.game.GameModeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pure Tests der Leaderboard-Regeln (ADR-0046): Mapping, Schwelle, Sortierung. */
class LeaderboardTest {

    private fun metrics(
        average: Double? = 60.0,
        firstNine: Double? = 70.0,
        checkout: Double? = 0.25,
        legs: Int = 12,
    ) = X01Metrics(
        dartsThrown = 30, pointsScored = 600, threeDartAverage = average, firstNineAverage = firstNine,
        checkoutAttempts = 4, checkoutHits = 1, checkoutRate = checkout, highestCheckout = 40,
        legsPlayed = legs, legsWon = 3,
    )

    @Test
    fun mappingUebernimmtKennzahlen() {
        assertEquals(
            LeaderboardStats("Tom", 60.0, 12, 0.25, 70.0),
            leaderboardStats("  Tom ", metrics()),
        )
    }

    @Test
    fun mappingOhneDartsLiefertNullAverageUndNullQuote() {
        val stats = leaderboardStats("Tom", metrics(average = null, firstNine = null, checkout = null, legs = 0))
        assertEquals(0.0, stats.threeDartAverage, 0.0)
        assertEquals(0, stats.x01Legs)
        assertNull(stats.checkoutRate)
        assertNull(stats.firstNineAverage)
    }

    @Test
    fun mappingBegrenztAufRulesBereiche() {
        val stats = leaderboardStats("x".repeat(80), metrics(average = 200.0, firstNine = -1.0, checkout = 1.5))
        assertEquals(MAX_THREE_DART_AVERAGE, stats.threeDartAverage, 0.0)
        assertEquals(0.0, stats.firstNineAverage!!, 0.0)
        assertEquals(1.0, stats.checkoutRate!!, 0.0)
        assertEquals(MAX_DISPLAY_NAME_LENGTH, stats.displayName.length)
    }

    @Test
    fun mappingNutztBestehendeX01Kennzahlen() {
        // 2 beendete X01-Legs + 1 offenes, je Aufnahme 3x S20 = 60 -> Average 60.
        fun leg(id: Long, finished: Boolean) = AnalyticsLeg(
            legId = id, matchId = 1, modeType = GameModeCatalog.X01, startScore = 501, doubleOut = true,
            matchStartedAt = 0, setNumber = null, legNumber = id.toInt(), winnerId = null, finished = finished,
            visits = (0 until 3).map { i ->
                AnalyticsVisit(
                    turnId = id * 10 + i, turnIndex = i, playerId = 7, bust = false, totalScored = 60,
                    darts = (1..3).map { AnalyticsDart(it, 20, 1, 20) },
                )
            },
        )
        val cricket = leg(9, true).copy(modeType = GameModeCatalog.CRICKET)
        val stats = leaderboardStats("Tom", computeX01Metrics(listOf(leg(1, true), leg(2, true), leg(3, false), cricket), 7))
        assertEquals(60.0, stats.threeDartAverage, 1e-9)
        assertEquals(2, stats.x01Legs)
    }

    @Test
    fun entryOfVerwirftUnvollstaendigeDokumente() {
        assertNull(leaderboardEntryOf("u", null, 50.0, 3, null, null))
        assertNull(leaderboardEntryOf("u", " ", 50.0, 3, null, null))
        assertNull(leaderboardEntryOf("u", "A", null, 3, null, null))
        assertNull(leaderboardEntryOf("u", "A", 50.0, null, null, null))
        assertNull(leaderboardEntryOf("u", "A", 50.0, -1, null, null))
        assertNull(leaderboardEntryOf("u", "A", Double.NaN, 1, null, null))
        assertEquals(
            LeaderboardEntry("u", LeaderboardStats("A", 50.0, 3, 0.5, 55.0)),
            leaderboardEntryOf("u", "A", 50.0, 3, 0.5, 55.0),
        )
    }

    @Test
    fun rankingSortiertNachAverageUndHaengtNichtGewerteteOhnePlatzAn() {
        val rows = rankLeaderboard(
            listOf(
                LeaderboardEntry("low", testStats("Low", 40.0, 50)),
                LeaderboardEntry("me", testStats("Me", 99.0, 9)),
                LeaderboardEntry("top", testStats("Top", 80.0, 10)),
                LeaderboardEntry("new", testStats("New", 20.0, 0)),
            ),
            ownUid = "me",
        )
        assertEquals(listOf("top", "low", "me", "new"), rows.map { it.entry.uid })
        assertEquals(listOf(1, 2, null, null), rows.map { it.rank })
        assertEquals(listOf(false, false, true, false), rows.map { it.isSelf })
    }

    @Test
    fun rankingGleichstandUndDoppelteUids() {
        val rows = rankLeaderboard(
            listOf(
                LeaderboardEntry("b", testStats("bert", 50.0, 20)),
                LeaderboardEntry("a", testStats("Anna", 50.0, 20)),
                LeaderboardEntry("c", testStats("Carl", 50.0, 30)),
                LeaderboardEntry("a", testStats("Anna", 50.0, 20)),
            ),
            ownUid = null,
        )
        assertEquals(listOf("c", "a", "b"), rows.map { it.entry.uid })
        assertEquals(listOf(1, 2, 3), rows.map { it.rank })
    }

    @Test
    fun rankingLeer() {
        assertEquals(emptyList<LeaderboardRow>(), rankLeaderboard(emptyList(), "me"))
    }
}
