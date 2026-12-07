# 0047 — AdMob nur im Online-Bereich: Platzierung, Consent, lazy Init, Test-IDs

**Status:** Akzeptiert

## Kontext
[ADR-0023](0023-firebase-optionale-online-schicht.md) erlaubt Werbung (AdMob inkl. Ad-Tracking)
nur im opt-in-Online-Modus. Offen waren Formate/Platzierung, DSGVO-Consent, wann das SDK startet
und wie die IDs bis zum Release gepflegt werden. Online-Matches gibt es noch nicht (ADR-0044).

## Entscheidung
- **Platzierung:** ein adaptives Anchored-Banner am unteren Rand von **Bestenliste** und
  **Freunde** (Scaffold-`bottomBar`, nur im stateful Einstieg; Previews/Tests bleiben werbefrei).
  Kein Banner im Konto-Screen, keine Interstitials/Rewarded. Erlaubte Orte als Enum
  `AdPlacement` (ohne Offline-Eintrag) + Quelltext-Wächter `AdPlacementGuardTest`.
- **Lazy:** `OnlineAds` (Gate) erzeugt das `AdsGateway` erst, wenn ein lokales Konto existiert
  **und** ein Online-Screen ein Banner anfordert. Manifest: `DELAY_APP_MEASUREMENT_INIT=true`,
  `MobileAdsInitProvider` vorsorglich entfernt (25.x bringt keinen mehr mit).
- **Consent (UMP):** pro Prozess einmal `requestConsentInfoUpdate` + Formular falls nötig, erst
  danach – nur bei `canRequestAds()` – `MobileAds.initialize` und Banner (`canRequestAds()` ist
  auch nach einer Ablehnung true → nur nicht personalisierte Anzeigen). Jeder Fehler (offline,
  Formular) = keine Werbung, kein Absturz; nächster Screen-Besuch versucht es erneut. Konto ›
  „Datenschutz-Einstellungen (Werbung)" öffnet das Privacy-Options-Formular (oder meldet „nicht
  nötig"); verlorene UMP-Callbacks (Rotation) enden still nach 60 s.
- **IDs:** Googles offizielle Test-IDs zentral in `app/build.gradle.kts` (`admobAppId` →
  Manifest-Placeholder, `admobBannerUnitId` → `BuildConfig.ADMOB_BANNER_UNIT_ID`); Tom ersetzt
  sie dort vor dem Release.
- **Versionen:** play-services-ads 25.5.0 + UMP 4.0.0 kompilieren mit Kotlin 2.2.10.

## Konsequenzen
+ Offline-Nutzer: kein UMP, kein SDK-Start, keine Ad-Anfrage (`AppContainerTest`, `OnlineAdsTest`).
- Das SDK bringt `play-services-measurement-sdk-api` (nur API, ohne Measurement-SDK inert),
  `ads-identifier`, `appset`, Privacy-Sandbox und WorkManager mit; WorkManager initialisiert sich
  per androidx-startup lokal beim App-Start (kein Netz). Merged Manifest enthält u.a. `INTERNET`,
  `AD_ID` und `ACCESS_ADSERVICES_*` — in [PRIVACY.md](../PRIVACY.md) offengelegt.
