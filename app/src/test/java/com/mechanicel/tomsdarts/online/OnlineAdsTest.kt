package com.mechanicel.tomsdarts.online

import android.app.Activity
import kotlinx.coroutines.test.runTest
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
 * Tests des Werbe-Gates [OnlineAds] (ADR-0047) mit [FakeAdsGateway]: kein UMP,
 * kein Mobile Ads SDK. Robolectric nur fuer die Activity-Parameter.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OnlineAdsTest {

    private val activity: Activity = Robolectric.buildActivity(Activity::class.java).get()
    private val gateway = FakeAdsGateway()
    private var signedIn = true
    private var gatewayCreated = 0

    private val ads = OnlineAds(
        isSignedIn = { signedIn },
        gatewayProvider = {
            gatewayCreated++
            gateway
        },
    )

    @Test
    fun abgemeldetWirdDasGatewayNieErzeugt() = runTest {
        signedIn = false

        assertFalse(ads.prepareBanner(activity, AdPlacement.LEADERBOARD))
        assertFalse(ads.prepareBanner(activity, AdPlacement.FRIENDS))
        assertEquals(PrivacyOptionsResult.SIGNED_OUT, ads.openPrivacyOptions(activity))
        assertNull(ads.createBanner(activity, 360))

        assertEquals("kein UMP/SDK ohne Login", 0, gatewayCreated)
        assertTrue(gateway.calls.isEmpty())
    }

    @Test
    fun angemeldetErstConsentDannSdkDannBanner() = runTest {
        assertTrue(ads.prepareBanner(activity, AdPlacement.LEADERBOARD))
        assertEquals(
            listOf("updateConsentInfo", "showConsentForm", "canRequestAds", "initializeSdk"),
            gateway.calls,
        )

        val banner = ads.createBanner(activity, 411)
        assertNotNull(banner)
        banner!!.destroy()
        assertEquals(listOf("createBanner:411", "destroy"), gateway.calls.takeLast(2))
    }

    @Test
    fun consentUndSdkNurEinmalProProzess() = runTest {
        assertTrue(ads.prepareBanner(activity, AdPlacement.LEADERBOARD))
        gateway.calls.clear()

        assertTrue(ads.prepareBanner(activity, AdPlacement.FRIENDS))

        assertEquals(listOf("canRequestAds"), gateway.calls)
        assertEquals(1, gatewayCreated)
    }

    @Test
    fun consentNichtErteilbarKeineWerbungUndKeinSdk() = runTest {
        // canRequestAds() == false: Consent (noch) nicht eingeholt bzw. nicht einholbar.
        // Nach einer Ablehnung liefert UMP true (nicht personalisierte Werbung).
        gateway.canRequest = false

        assertFalse(ads.prepareBanner(activity, AdPlacement.LEADERBOARD))
        assertFalse("initializeSdk" in gateway.calls)
        assertNull(ads.createBanner(activity, 360))
    }

    @Test
    fun consentAbfrageScheitertKeineWerbungKeinAbsturz() = runTest {
        gateway.consentUpdateFailure = AdsException("offline")

        assertFalse(ads.prepareBanner(activity, AdPlacement.LEADERBOARD))
        assertEquals(listOf("updateConsentInfo"), gateway.calls)

        // Beim naechsten Screen-Besuch wird erneut versucht.
        gateway.consentUpdateFailure = null
        assertTrue(ads.prepareBanner(activity, AdPlacement.LEADERBOARD))
    }

    @Test
    fun consentFormularFehlerKeineWerbung() = runTest {
        gateway.consentFormFailure = AdsException("form")

        assertFalse(ads.prepareBanner(activity, AdPlacement.FRIENDS))
        assertFalse("initializeSdk" in gateway.calls)
    }

    @Test
    fun loginPruefungScheitertKeineWerbung() = runTest {
        val failing = OnlineAds(isSignedIn = { error("DataStore kaputt") }, gatewayProvider = { gateway })

        assertFalse(failing.prepareBanner(activity, AdPlacement.LEADERBOARD))
        assertEquals(PrivacyOptionsResult.FAILED, failing.openPrivacyOptions(activity))
        assertTrue(gateway.calls.isEmpty())
    }

    @Test
    fun datenschutzOptionenWerdenGezeigtWennNoetig() = runTest {
        assertEquals(PrivacyOptionsResult.SHOWN, ads.openPrivacyOptions(activity))
        assertEquals(
            listOf("updateConsentInfo", "isPrivacyOptionsRequired", "showPrivacyOptionsForm"),
            gateway.calls,
        )
        assertFalse("Datenschutz-Optionen initialisieren kein SDK", "initializeSdk" in gateway.calls)
    }

    @Test
    fun datenschutzOptionenNichtNoetigOderFehler() = runTest {
        gateway.privacyOptionsRequired = false
        assertEquals(PrivacyOptionsResult.NOT_REQUIRED, ads.openPrivacyOptions(activity))

        gateway.privacyOptionsRequired = true
        gateway.privacyFormFailure = AdsException("form")
        assertEquals(PrivacyOptionsResult.FAILED, ads.openPrivacyOptions(activity))
    }

    @Test
    fun platzierungenNurImOnlineBereich() {
        // Der Offline-Kern hat bewusst keine Platzierung (ADR-0047).
        assertEquals(setOf("LEADERBOARD", "FRIENDS"), AdPlacement.entries.map { it.name }.toSet())
    }
}
