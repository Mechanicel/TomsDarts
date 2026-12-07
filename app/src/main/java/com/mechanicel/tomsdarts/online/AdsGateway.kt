package com.mechanicel.tomsdarts.online

import android.app.Activity
import android.view.View

/**
 * Schmale Abstraktion ueber Google Mobile Ads + UMP (ADR-0047). Die App kennt nur
 * dieses Interface; die SDK-Implementierung ist [GoogleMobileAdsGateway], Tests
 * nutzen Fakes.
 *
 * Das Erzeugen eines Gateways darf NICHTS initialisieren (kein SDK, kein Netz).
 * Wann welche Methode laufen darf, entscheidet ausschliesslich [OnlineAds].
 */
interface AdsGateway {

    /** Aktualisiert die Consent-Informationen (UMP, Netzwerk). Wirft bei Fehlern. */
    suspend fun updateConsentInfo(activity: Activity)

    /** Zeigt das Consent-Formular, falls UMP es verlangt (z.B. EWR, noch keine Wahl). */
    suspend fun showConsentFormIfRequired(activity: Activity)

    /** Ob nach aktuellem Consent-Stand Anzeigen angefragt werden duerfen. */
    fun canRequestAds(): Boolean

    /** Ob UMP einen Einstieg in die Datenschutz-Optionen verlangt (nach [updateConsentInfo]). */
    fun isPrivacyOptionsRequired(): Boolean

    /** Zeigt das Formular der Datenschutz-Optionen (Consent aendern). Wirft bei Fehlern. */
    suspend fun showPrivacyOptionsForm(activity: Activity)

    /** Initialisiert das Mobile Ads SDK (einmalig, erst nach Consent). */
    suspend fun initializeSdk()

    /** Erzeugt ein adaptives Banner fuer [widthDp] und startet das Laden. */
    fun createBanner(activity: Activity, widthDp: Int): AdBanner
}

/** Ein geladenes/ladendes Banner; [destroy] gibt es frei. */
interface AdBanner {
    val view: View
    fun destroy()
}

/**
 * Die einzigen Stellen, an denen Werbung erscheinen darf (ADR-0047): Bildschirme
 * der optionalen Online-Schicht. Der Offline-Kern (Spiel, Setup, Profile,
 * Statistik, Einstellungen) hat bewusst keinen Eintrag - ohne Platzierung kann
 * dort kein Banner angefragt werden.
 */
enum class AdPlacement {
    LEADERBOARD,
    FRIENDS,
}

/** Ergebnis von [OnlineAds.openPrivacyOptions]. */
enum class PrivacyOptionsResult {
    /** Formular wurde gezeigt. */
    SHOWN,

    /** Fuer diesen Nutzer/Standort gibt es keine Optionen (z.B. ausserhalb des EWR). */
    NOT_REQUIRED,

    /** Nicht angemeldet - Werbung (und damit UMP) bleibt unberuehrt. */
    SIGNED_OUT,

    /** Consent-Abfrage gescheitert (z.B. offline). */
    FAILED,
}
