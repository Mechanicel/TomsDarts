package com.mechanicel.tomsdarts.online

import android.app.Activity
import android.view.View
import kotlinx.coroutines.awaitCancellation

/**
 * Fake-[AdsGateway] (ADR-0047): kein UMP, kein Mobile Ads SDK, kein Netz.
 * Protokolliert alle Aufrufe in [calls].
 */
class FakeAdsGateway : AdsGateway {
    val calls = mutableListOf<String>()

    /** Ergebnis von [canRequestAds] (Consent erteilt bzw. nicht noetig). */
    var canRequest = true
    var privacyOptionsRequired = true
    var consentUpdateFailure: Exception? = null
    var consentFormFailure: Exception? = null
    var privacyFormFailure: Exception? = null

    /** Formular kehrt nie zurueck (verlorener UMP-Callback, z.B. Rotation). */
    var privacyFormHangs = false

    override suspend fun updateConsentInfo(activity: Activity) {
        calls += "updateConsentInfo"
        consentUpdateFailure?.let { throw it }
    }

    override suspend fun showConsentFormIfRequired(activity: Activity) {
        calls += "showConsentForm"
        consentFormFailure?.let { throw it }
    }

    override fun canRequestAds(): Boolean {
        calls += "canRequestAds"
        return canRequest
    }

    override fun isPrivacyOptionsRequired(): Boolean {
        calls += "isPrivacyOptionsRequired"
        return privacyOptionsRequired
    }

    override suspend fun showPrivacyOptionsForm(activity: Activity) {
        calls += "showPrivacyOptionsForm"
        privacyFormFailure?.let { throw it }
        if (privacyFormHangs) awaitCancellation()
    }

    override suspend fun initializeSdk() {
        calls += "initializeSdk"
    }

    override fun createBanner(activity: Activity, widthDp: Int): AdBanner {
        calls += "createBanner:$widthDp"
        val view = View(activity)
        return object : AdBanner {
            override val view: View = view
            override fun destroy() {
                calls += "destroy"
            }
        }
    }
}
