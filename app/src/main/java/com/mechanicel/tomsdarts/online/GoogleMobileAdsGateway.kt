package com.mechanicel.tomsdarts.online

import android.app.Activity
import android.content.Context
import android.view.View
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.MobileAds
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * [AdsGateway] auf Basis von Google Mobile Ads + UMP (ADR-0047).
 *
 * **Lazy:** Der Konstruktor beruehrt kein SDK. Der automatische
 * `MobileAdsInitProvider` ist im Manifest entfernt, App-Measurement verzoegert
 * (`DELAY_APP_MEASUREMENT_INIT`); UMP und SDK laufen erst, wenn [OnlineAds]
 * sie nach Login auf einem Online-Screen anstoesst.
 *
 * @param bannerUnitId Anzeigenblock-ID des adaptiven Banners (BuildConfig, ADR-0047).
 */
class GoogleMobileAdsGateway(
    context: Context,
    private val bannerUnitId: String,
) : AdsGateway {

    private val appContext: Context = context.applicationContext

    private val consentInformation: ConsentInformation
        get() = UserMessagingPlatform.getConsentInformation(appContext)

    override suspend fun updateConsentInfo(activity: Activity) = suspendCancellableCoroutine { cont ->
        consentInformation.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            { if (cont.isActive) cont.resume(Unit) },
            { error -> if (cont.isActive) cont.resumeWithException(AdsException(error.message)) },
        )
    }

    override suspend fun showConsentFormIfRequired(activity: Activity) = suspendCancellableCoroutine { cont ->
        UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { error ->
            if (!cont.isActive) return@loadAndShowConsentFormIfRequired
            if (error == null) cont.resume(Unit) else cont.resumeWithException(AdsException(error.message))
        }
    }

    override fun canRequestAds(): Boolean = consentInformation.canRequestAds()

    override fun isPrivacyOptionsRequired(): Boolean =
        consentInformation.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    override suspend fun showPrivacyOptionsForm(activity: Activity) = suspendCancellableCoroutine { cont ->
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { error ->
            if (!cont.isActive) return@showPrivacyOptionsForm
            if (error == null) cont.resume(Unit) else cont.resumeWithException(AdsException(error.message))
        }
    }

    override suspend fun initializeSdk() {
        // Google empfiehlt die Initialisierung abseits des Main-Threads.
        withContext(Dispatchers.IO) {
            suspendCancellableCoroutine { cont ->
                MobileAds.initialize(appContext) { if (cont.isActive) cont.resume(Unit) }
            }
        }
    }

    override fun createBanner(activity: Activity, widthDp: Int): AdBanner {
        val adView = AdView(activity).apply {
            adUnitId = bannerUnitId
            setAdSize(AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(activity, widthDp))
            loadAd(AdRequest.Builder().build())
        }
        return object : AdBanner {
            override val view: View = adView
            override fun destroy() = adView.destroy()
        }
    }
}

/** Fehler aus UMP/Mobile Ads; fuehrt in [OnlineAds] nur zu „keine Werbung". */
class AdsException(message: String?) : Exception(message)
