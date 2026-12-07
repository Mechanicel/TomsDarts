package com.mechanicel.tomsdarts.online

import android.app.Activity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Gate der Werbung (ADR-0023/0047): entscheidet, ob und wann das [AdsGateway]
 * (UMP + Mobile Ads SDK) ueberhaupt angefasst wird.
 *
 * - **Strikt lazy:** Ohne lokal gespeichertes Konto ([isSignedIn]) wird der
 *   [gatewayProvider] nie aufgerufen - kein SDK, kein UMP, kein Netz. Auch
 *   angemeldet passiert erst etwas, wenn ein Online-Screen ([AdPlacement]) ein
 *   Banner anfordert.
 * - **Consent zuerst:** Pro Prozess einmal Consent-Info aktualisieren, Formular
 *   zeigen falls noetig; nur bei [AdsGateway.canRequestAds] wird das SDK
 *   initialisiert und ein Banner erlaubt.
 * - **Nie abstuerzen:** Jeder Fehler bedeutet schlicht „keine Werbung".
 */
class OnlineAds(
    private val isSignedIn: suspend () -> Boolean,
    private val gatewayProvider: () -> AdsGateway,
) {
    private val gateway: AdsGateway by lazy(gatewayProvider)
    private val mutex = Mutex()
    private var consentInfoUpdated = false
    private var consentFormHandled = false
    @Volatile private var sdkInitialized = false

    /**
     * Bereitet ein Banner fuer [placement] vor: Login pruefen, Consent einholen,
     * SDK initialisieren. Liefert `true`, wenn ein Banner angefragt werden darf.
     */
    @Suppress("UNUSED_PARAMETER") // Platzierung begrenzt Werbung typsicher auf Online-Screens.
    suspend fun prepareBanner(activity: Activity, placement: AdPlacement): Boolean = guarded(false) {
        if (!isSignedIn()) return@guarded false
        mutex.withLock {
            ensureConsentInfo(activity)
            if (!consentFormHandled) {
                gateway.showConsentFormIfRequired(activity)
                consentFormHandled = true
            }
            if (!gateway.canRequestAds()) return@withLock false
            if (!sdkInitialized) {
                gateway.initializeSdk()
                sdkInitialized = true
            }
            true
        }
    }

    /** Erzeugt das Banner (nur nach erfolgreichem [prepareBanner] aufrufen). */
    fun createBanner(activity: Activity, widthDp: Int): AdBanner? =
        if (sdkInitialized) runCatching { gateway.createBanner(activity, widthDp) }.getOrNull() else null

    /**
     * Oeffnet die Datenschutz-Optionen der Werbung (Konto-Screen). Nur angemeldet;
     * aktualisiert vorher die Consent-Info, falls in diesem Prozess noch nicht geschehen.
     */
    suspend fun openPrivacyOptions(activity: Activity): PrivacyOptionsResult = guarded(PrivacyOptionsResult.FAILED) {
        if (!isSignedIn()) return@guarded PrivacyOptionsResult.SIGNED_OUT
        mutex.withLock {
            ensureConsentInfo(activity)
            if (gateway.isPrivacyOptionsRequired()) {
                gateway.showPrivacyOptionsForm(activity)
                PrivacyOptionsResult.SHOWN
            } else {
                PrivacyOptionsResult.NOT_REQUIRED
            }
        }
    }

    private suspend fun ensureConsentInfo(activity: Activity) {
        if (!consentInfoUpdated) {
            gateway.updateConsentInfo(activity)
            consentInfoUpdated = true
        }
    }

    private inline fun <T> guarded(fallback: T, block: () -> T): T =
        try {
            block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            fallback
        }
}
