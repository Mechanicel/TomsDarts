package com.mechanicel.tomsdarts.data

import android.app.Activity
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import com.mechanicel.tomsdarts.online.AdPlacement
import com.mechanicel.tomsdarts.online.LeaderboardAutoUpload
import com.mechanicel.tomsdarts.online.PrivacyOptionsResult
import com.mechanicel.tomsdarts.online.UploadResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Leichter Integrationstest fuer [AppContainer]: prueft, dass der manuelle
 * DI-Container die Repositories nicht-null bereitstellt und eine Mini-Operation
 * end-to-end ueber das echte [TomsDartsDatabase.getInstance]-Singleton
 * funktioniert.
 *
 * Bewusst **eine einzige** Testmethode: [AppContainer] nutzt die datei-basierte
 * Singleton-DB (`tomsdarts.db`). Das prozessweite [TomsDartsDatabase] INSTANCE
 * ueberlebt einzelne Robolectric-Testmethoden, dessen SQLite-Connection wird
 * aber zwischen den Methoden vom Robolectric-Shadow invalidiert ("Illegal
 * connection pointer"). Daher wird der Container hier nur innerhalb genau einer
 * Sandbox konstruiert und benutzt. Der Test bleibt zudem **idempotent**: er
 * prueft additiv (eigener Marker-Datensatz) und raeumt ihn am Ende wieder auf.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppContainerTest {

    @Test
    fun providesRepositoriesAndWorksEndToEnd() = runBlocking {
        val container = AppContainer(ApplicationProvider.getApplicationContext<Context>())

        assertNotNull("playerRepository darf nicht null sein", container.playerRepository)
        assertNotNull("matchRepository darf nicht null sein", container.matchRepository)
        assertNotNull("statsRepository darf nicht null sein", container.statsRepository)
        assertNotNull("settingsRepository darf nicht null sein", container.settingsRepository)

        // Optionale Online-Schicht (ADR-0044): Bauen + Sitzungs-Check ohne lokales
        // Konto initialisieren Firebase NICHT (lazy, kein Netz fuer Offline-Nutzer).
        val context = ApplicationProvider.getApplicationContext<Context>()
        container.accountRepository.verifySession()
        container.accountRepository.syncCloudProfile("Tom")
        assertNotNull("friendsRepository darf nicht null sein", container.friendsRepository)
        // Leaderboard (ADR-0046): ohne Konto weder Upload noch Schalter-Aenderung mit Netz.
        assertEquals(UploadResult.SIGNED_OUT, container.leaderboardRepository.uploadIfEnabled())
        assertEquals(UploadResult.SIGNED_OUT, container.leaderboardRepository.setShareStats(false))
        (container.matchFinishedListener as LeaderboardAutoUpload).launchUpload().join()
        assertNull("ohne Login kein Konto", container.accountRepository.account.first())
        // Werbung (ADR-0047): ohne Login weder UMP noch Mobile Ads SDK - das Gate
        // antwortet, bevor das Gateway ueberhaupt erzeugt wird.
        val activity = Robolectric.buildActivity(Activity::class.java).get()
        assertFalse(container.onlineAds.prepareBanner(activity, AdPlacement.LEADERBOARD))
        assertEquals(PrivacyOptionsResult.SIGNED_OUT, container.onlineAds.openPrivacyOptions(activity))
        assertNull("ohne Login kein Banner", container.onlineAds.createBanner(activity, 360))
        assertTrue(
            "FirebaseApp darf ohne Login nicht initialisiert sein",
            FirebaseApp.getApps(context).isEmpty(),
        )

        val repo = container.playerRepository
        // Eindeutiger Marker-Name, damit der Test nicht von evtl. vorhandenen
        // Datensaetzen des datei-basierten Singletons abhaengt.
        val uniqueName = "AppContainerProbe-${System.nanoTime()}"
        val id = repo.addPlayer(uniqueName)
        assertTrue("addPlayer muss positive ID liefern", id > 0)

        try {
            val found = repo.observePlayers().first().firstOrNull { it.id == id }
            assertNotNull("Angelegter Spieler muss ueber den Container lesbar sein", found)
            assertEquals(uniqueName, found!!.name)
        } finally {
            // Idempotenz: angelegten Datensatz wieder entfernen.
            repo.getPlayer(id)?.let { repo.deletePlayer(it) }
        }
    }
}
