package com.mechanicel.tomsdarts.online

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Architektur-Waechter (ADR-0047): Werbung darf nur im Online-Bereich angefragt
 * werden. Prueft per Quelltext-Scan, dass Banner und Werbe-Gate ausschliesslich
 * von den erlaubten Dateien referenziert werden - nie vom Offline-Kern.
 */
class AdPlacementGuardTest {

    private val sources: List<File> = listOf(File("src/main/java"), File("app/src/main/java"))
        .first { it.isDirectory }
        .walkTopDown()
        .filter { it.isFile && it.extension == "kt" }
        .toList()

    private fun filesUsing(token: String): Set<String> =
        sources.filter { token in it.readText() }.map { it.name }.toSet()

    @Test
    fun bannerNurAufLeaderboardUndFreunden() {
        assertEquals(
            setOf("OnlineAdBanner.kt", "LeaderboardScreen.kt", "FriendsScreen.kt"),
            filesUsing("OnlineAdBanner("),
        )
    }

    @Test
    fun werbeSdkNurImGateway() {
        assertEquals(setOf("GoogleMobileAdsGateway.kt"), filesUsing("com.google.android.gms.ads"))
        assertEquals(setOf("GoogleMobileAdsGateway.kt"), filesUsing("com.google.android.ump"))
    }

    @Test
    fun werbeGateNurImOnlineBereich() {
        assertEquals(
            setOf("AccountViewModel.kt", "OnlineAdBanner.kt"),
            filesUsing(".onlineAds"),
        )
    }
}
