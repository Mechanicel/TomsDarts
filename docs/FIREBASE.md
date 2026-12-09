# TomsDarts — Firebase-/Online-Konzept

> Konzeptebene zu den optionalen Online-Features, die in Roadmap-Phase 7 umgesetzt
> werden. Der Grundsatz liegt in [ADR-0023](decisions/0023-firebase-optionale-online-schicht.md);
> die atomare Bau-Checkliste findet sich in [ROADMAP.md](ROADMAP.md#phase-7--online-firebase-opt-in).

## Grundprinzip

**Offline-Kern garantiert, Online strikt opt-in.** Die App lädt und läuft
vollständig offline, ohne Netzwerkverbindung oder Benutzerkonto. Alle Firebase-Features
(Login, Online-Multiplayer, Leaderboards, Freunde) sind reine Zusatzschicht.
Nutzer, die kein Konto haben oder online-Funktionen nicht nutzen, sehen kein
Feature-Verlust und kein Tracking.

Sobald ein Nutzer sich mit Google Sign-In authentifiziert oder Online-Features
nutzt, werden:
- Lokale Daten optional ins Cloud-Profil synchronisiert.
- Werbung (Google AdMob) geladen und angezeigt.
- Ad-Tracking (Impressionen, Klicks, zielgruppen-basiert) aktiviert.

Diese Trennung ist das Kernmerkmal: **Offline bleibt frei, Online trägt Werbung**.

## Features

### Login (Firebase Auth, Google Sign-In)

**Einziger Anbieter:** Google via Android Credential Manager (Unified Sign-In,
Passkeys, biometrisch, PINs). Keine eigene Registrierung (E-Mail/Passwort nur
als optionale Ergänzung später).

**Verhalten:**
- Tap „Mit Google anmelden" in der App.
- Credential Manager öffnet Auswahlmenü (bestehende Konten oder neues Konto).
- Nach Authentifizierung: Nutzer-Email + Google ID lokal speichern, lokales
  Profil mit Cloud-Profil verlinken (Mapping).
- **Logout:** Cloud-Link-Auflösen, Gerätedaten bleiben lokal.
- **Konto-Löschung:** Cloud-Profil + alle Cloud-Daten (Freunde, Leaderboard-Einträge)
  löschen; lokale Daten bleiben (Spieler, Matches, Stats).

**Anti-Pattern:** Kein Zwangs-Login, keine Netzwerk-Blockade für Offline-Nutzung.

### Echtzeit-Online-Multiplayer

**Match-Architektur:**
- Ein Spieler erstellt ein Online-Match in der App (Spielmodus, Regeln).
- Ein oder mehrere Freunde erhalten eine Einladung (über das Freunde-System).
- Beigetroffene Spieler sehen Live-Würfe der anderen Spieler (Echtzeit-Sync).

**Synchronisation:**
- Würfe eines lokalen Spiels sind zunächst lokal (Room). Beim Beigetreten zu
  einem Online-Match werden Würfe live als **Events** an die anderen Teilnehmer
  übertragen.
- **Source of Truth bleibt lokal:** Jeder Teilnehmer führt das Spiel lokal auf
  seinem Gerät durch (mit MatchEngine); Würfe werden als Events synchronisiert.
- **Disconnect-Handling:** Netzwerkabbruch → Match pausiert, bei Wiederkehr
  können lokale Würfe nachgezogen werden (Replay/Conflict-Auflösung).

**Lobby/Einladung:**
- Nutzer kann Freunde per In-App-Einladung zu einem Match laden.
- Freund akzeptiert → tritt dem Spiels bei.
- Start-Kriterium: Alle geladen-en Freunde Bereit signalisiert haben (oder Timeout).

### Globales Leaderboard

**Kennzahlen-Kandidaten** (aus [ADR-0005](decisions/0005-analytics.md) + Phase-7-Entscheidung):
- **3-Dart-Average:** Durchschnittliche Punktzahl pro Dreier-Satz.
- **First-9-Average:** Durchschnittliche Punktzahl in den ersten 9 Darts.
- **Checkout-Quote (%):** Anteil erfolgreich geschlossener Beine / Spiele.
- Evtl. weitere: Trefferverteilung, Beste Session, …

**Aggregation & Abfrage:** umgesetzt nach [ADR-0046](decisions/0046-leaderboard-stats-upload.md)
— Schalter „Statistik teilen" lädt die lokal berechneten X01-Kennzahlen nach `leaderboard/{uid}`;
die Bestenliste fragt Top 100 ab 10 Legs ab (`x01Legs >= 10`, sortiert nach 3DA, Composite-Index
in [`firestore.indexes.json`](../firestore.indexes.json)); „Freunde" lädt die Einträge der Freunde
per Dokument-ID. Keine Cloud Functions; Werte sind selbst gemeldet.

**Anti-Cheat:**
- Bei Selbsteingabe von Würfen besteht Cheat-Risiko. Mitigationen:
  - Vertrauens-Scores auf Basis von Match-Konsistenz (z. B. statistische Ausreißer).
  - Markierung verdächtiger Einträge / Ausschluss aus Ranking.
  - Später: Video-Verifikation (TBD).

### Freunde-System

**Operationen:**
- **Code/Suche:** Freunde via eindeutigem Code oder Nutzernamen-Suche hinzufügen.
- **Anfragen:** „Anfrage senden" → Empfänger sieht „Anfrage hängig" → akzeptieren oder
  ablehnen.
- **Verwaltung:** Freund entfernen (bidirektional).

**Datenmodell (Firestore):** umgesetzt nach [ADR-0045](decisions/0045-firestore-datenmodell-freunde.md)
— privates `users/{uid}`, öffentliches Minimal-Profil `profiles/{uid}`, reservierte
`friendCodes/{code}`, `friendRequests/{from_to}` und `friendships/{uidA_uidB}`; Regeln in
[`firestore.rules`](../firestore.rules). Freundescode: 8 Zeichen, angezeigt als `ABCD-EFGH`.

**Offline:** Der Freunde-Screen zeigt ohne Verbindung eine klare Meldung mit „Erneut
versuchen"; ein lokaler Cache der Freundesliste ist zurückgestellt.

### Freunde-Leaderboards

**Funktionalität:** Dieselben Kennzahlen wie das globale Leaderboard, aber
gefiltert auf den eigenen Freundes-Kreis.

**UI-Integration:** Leaderboard-Screen mit Umschalter „Alle / Freunde"
(Toggle oder Tabs).

## Projekt-Setup (Firebase Console)

**Stand 2026-10-01** — in der Console angelegt. Seit Dezember 2026 sind Firebase Auth +
Firestore und das `google-services`-Plugin eingebunden, lazy: Firebase startet erst nach aktivem
Login ([ADR-0044](decisions/0044-online-schicht-umsetzung.md)).

- **Projekt:** ID `tomsdarts` (Projekt-Nr. 467221064644), **Spark-Tarif** (kostenlos).
- **Android-App:** `com.mechanicel.tomsdarts` registriert; Debug- und Release-SHA-1/-256
  eingetragen (Release = Upload-Keystore `~/keystores/tomsdarts-upload.jks`, Alias `upload`,
  außerhalb des Repos; Stand 2026-12-09). Die Play-App-Signing-SHA folgt, sobald die App in der
  Play Console existiert.
- **Authentication:** Anbieter **Google** aktiviert; öffentlicher Name „TomsDarts";
  Support-Mail vorläufig Toms private Adresse (Umstellung auf eine Projekt-Adresse
  steht im [BACKLOG](BACKLOG.md#firebase--online-phase-7--offene-entscheidungen-tom)).
- **Firestore:** `(default)`-Datenbank, Region **`europe-west3` (Frankfurt)** — nicht
  nachträglich änderbar; **keine Backups** (bräuchten den Blaze-Tarif). Security Rules aus
  `firestore.rules` und der Leaderboard-Index (`x01ThreeDartAverage` ↓, `x01Legs` ↓) sind seit
  2026-12-09 veröffentlicht bzw. angelegt.
- **API-Key** („Android key (auto created by Firebase)", der aus `google-services.json`):
  auf 25 Firebase-APIs und auf Android-Apps `com.mechanicel.tomsdarts` mit Debug- und
  Release-SHA-1 beschränkt (2026-12-09). Neue Signaturzertifikate (z.B. Play App Signing) müssen
  hier zusätzlich eingetragen werden, sonst scheitern Auth/Firestore.
- **Google Analytics:** Verknüpfung am 2026-12-09 **getrennt** (ADR-0023: kein Analytics).
- **`app/google-services.json`:** versioniert (ADR-0023). Enthält einen Android-OAuth-Client
  (`client_type` 1) und einen Web-Client (`client_type` 3).

**Warum `google-services.json` kein Geheimnis ist:** Die Datei enthält nur
Client-Konfiguration (Projekt-ID, App-ID, API-Key, OAuth-Client-IDs), die ohnehin in
jeder ausgelieferten APK steckt und daraus auslesbar ist. Der Schutz der Daten hängt
nicht an ihrer Geheimhaltung, sondern an:
- **Firestore Security Rules** (serverseitige Zugriffskontrolle),
- der **SHA-Bindung** der Android-OAuth-Clients an Paketname + Signaturzertifikat,
- der **API-Key-Einschränkung** in der Google Cloud Console (nur Android-Apps mit
  Paketname/SHA, nur benötigte APIs),
- **App Check** (Play Integrity) gegen fremde Clients.

**Niemals ins Repo:** Service-Account-Keys (Admin-SDK-JSON), Release-Keystore
(`*.jks`/`*.keystore`, per `.gitignore` ausgeschlossen) sowie deren Passwörter
(auch nicht in `local.properties`-Kopien oder Gradle-Dateien).

**Hinweis Secret-Scanning:** GitHubs Secret-Scanning meldet den Firebase-API-Key
(`AIza…`) in `google-services.json` möglicherweise als Leak. Das ist ein **bekannter
Fehlalarm** — der Key ist ein öffentlicher Client-Identifier (siehe oben) und kann als
„false positive"/„used in tests" geschlossen werden.

**Hinweis für die Auth-Umsetzung:** Google Sign-In über den Android Credential Manager
(`GetGoogleIdOption`) braucht als `serverClientId` die **Web-Client-ID**
(`client_type` 3 aus `google-services.json`), nicht die Android-Client-ID.

## Firebase-Produktzuordnung (grob)

- **Firebase Auth:** Google Sign-In via Credential Manager.
- **Firestore:** Nutzer-Profile, Freundschaften, Freunde-Anfragen, Rankings
  (Leaderboard-Einträge). Security Rules sind **verpflichtend** (kein öffentlicher
  Lesezugriff auf alle Nutzer-Daten).
- **Firestore vs. Realtime Database:** Für Live-Multiplayer-Sync (Würfe als Events)
  bleibt die Wahl **offen**. Firestore ist transaktionssicher, Realtime DB ist
  schneller für echtzeitige Sync. Proof-of-Concept in Phase 7 entscheidet.
- **Cloud Functions:** Optional für Backend-seitige Leaderboard-Aggregation
  (z. B. täglich Kennzahlen rollup-en); kann auch client-seitig erfolgen.
- **Google Mobile Ads SDK:** AdMob-Banners/Interstitials (siehe unten).

**Explizit ausgeschlossen:**
- Firebase Analytics / Crashlytics (keine Telemetrie).
- Firebase Remote Config (keine dynamische Feature-Gating ohne lokale Kontrolle).

## Werbung (Monetarisierung)

**Platzierung:** Google AdMob-Werbung wird **nur im Online-Modus** geladen und
angezeigt. Offline-Kern zeigt keine Anzeigen.

**Umsetzung ([ADR-0047](decisions/0047-admob-nur-online.md)):** adaptives Banner unten auf
Bestenliste und Freunde; keine Interstitials/Rewarded. UMP-Consent vor der ersten Anfrage; SDK und
UMP starten erst nach Login beim Öffnen eines dieser Screens (Gate `OnlineAds`). Konto ›
„Datenschutz-Einstellungen (Werbung)" öffnet die UMP-Datenschutz-Optionen. Ein Banner im
Online-Match-Screen folgt mit dem Online-Match (BACKLOG).

**AdMob-IDs:** Stehen oben in `app/build.gradle.kts`. **Debug**-Builds nutzen Googles
**Test-IDs** (keine echten Anzeigen beim Entwickeln, kein Risiko ungültiger Zugriffe),
**Release**-Builds die echten IDs der AdMob-App „TomsDarts" (`ca-app-pub-5059424171471768~9876874374`,
Anzeigenblock „Online-Banner (Bestenliste/Freunde)" `ca-app-pub-5059424171471768/2101104947`).
Die App-ID landet per Manifest-Placeholder in `com.google.android.gms.ads.APPLICATION_ID`, die
Banner-ID in `BuildConfig.ADMOB_BANNER_UNIT_ID`. Die DSGVO-Nachricht „TomsDarts DSGVO-Einwilligung"
(Datenschutz & Mitteilungen › Europäische Verordnungen) ist seit 2026-12-09 veröffentlicht: Deutsch
(+ Englisch), Buttons „Einwilligen", „Nicht einwilligen" (alle Länder) und „Optionen verwalten",
Datenschutz-URL https://tomsdarts.vercel.app/datenschutz. Die Info-Seite liegt im Vercel-Projekt
`tomsdarts` (Root `site/`, Auto-Deploy bei Merge auf `main`).

**Ad-Consent (UMP / DSGVO):**
- Google User Messaging Platform (UMP SDK) einbinden.
- Nutzer beim ersten Online-Login fragen: „Personalisierte Werbung erlauben?"
  (mit Opt-Out-Option).
- DSGVO-konform: Essentielle Cookies (Auth, Session) funktionieren auch bei Opt-Out;
  personalisierte Ads nur mit Consent.

**Verhältnis zum Tracking-Prinzip:**
- Offline-Kern: **Null Werbung, null Tracking.**
- Online-Modus: **Werbung + Ad-Tracking akzeptiert** (Impressionen, Klicks,
  Zielgruppen-Daten).
- Bewusste Ausnahme von „keine Tracking-Abhängigkeiten" (siehe ADR-0023).
- Firebase Analytics/Crashlytics weiterhin ausgeschlossen.

## Verhältnis zum Offline-Kern

**Room bleibt Source of Truth:** Alle lokalen Spielstände, Profile, Statistiken
sind in Room persistiert. Firestore-Daten sind **Ergänzung**, nicht Quelle.

**Sync-Modell:**
- Lokale Matches/Würfe werden in Room geschrieben wie bisher.
- Opt-in: Nutzer kann lokale Kennzahlen ins Cloud-Profil syncen (Button „Statistik teilen").
- Offline-Käufe (lokale Matches) werden lokal persistiert und — bei Verbindung —
  optional gespeichert; kein Zwangs-Upload.

**Online-Matches zusätzlich lokal persistiert:** Online-Multiplayer-Spiele
werden lokal wie normale Matches in Room gespeichert + zusätzlich in Firestore
(für Replikation/Freunde-Einsicht).

**Lokaler Mehrspieler unverändert:** Der bisherige lokale 2-Spieler-Modus
([ADR-0015](decisions/0015-mehrspieler-match-legs-sets.md)) bleibt komplett offline,
kein Firebase-Call. Online-Multiplayer ist ein zusätzlicher Spielmodus.

**Offline-Kern + Werbung:** Werbung wird nur geladen, wenn der Nutzer online ist
und authentifiziert. Offline-Nutzer initialisieren weder AdMob-SDK noch UMP und sehen keine Ads (das SDK ist gebündelt, bleibt aber inaktiv).

## Datenschutz

**Privacy Policy + Data-Safety-Antworten:** Entwurf in [PRIVACY.md](PRIVACY.md) (zum Hosten). Ursprüngliche Gliederung:
- Abschnitt zu Firebase Auth (Google-Login, Email-Speicherung).
- Abschnitt zu Firestore (Nutzer-Profil, Freundschaften, Cloud-Leaderboard-Daten).
- Abschnitt zu Google AdMob (Ad-Tracking, Personalisierung).
- Nutzer-Rechte: Zugriff auf Cloud-Daten, Berichtigung, Löschung / Kontolöschung.

**Play-Store-Data-Safety-Formular (ADR-0017):**
- Ad-Datenerfassung: ja (bei Online-Nutzung).
- Nutzer-Daten: E-Mail (für Auth), Profil (Cloud), Ad-Impression-Log.
- Sicherheitspraktiken: HTTPS, Authentifizierung, Security Rules.
- Data-Sharing: Google Ads (für Werbung), kein Datenverkauf.

**DSGVO / Serverregion:**
- Firebase-Serverregion **EU**: Firestore liegt in `europe-west3` (Frankfurt), siehe
  [Projekt-Setup](#projekt-setup-firebase-console).
- Datenschutzbefähigung: Google Data Processing Amendment (DPA).
- Konto-Löschungs-Prozess: In-App-Menü → „Konto löschen" → Cloud-Daten + Auth
  gelöscht, lokale Daten bleiben.

**Datensicherheit (Security Rules):** strikte Regeln in [`firestore.rules`](../firestore.rules)
(Eigentümer-Prinzip, Feld-/Typ-/Längenprüfung, kein Auflisten fremder Profile), siehe
[ADR-0045](decisions/0045-firestore-datenmodell-freunde.md).

### Security Rules veröffentlichen

Die Regeln werden manuell veröffentlicht (Tom), **bevor** die Freunde-Funktion genutzt wird —
bis dahin lehnt die Datenbank im Produktionsmodus jeden Zugriff ab (die App zeigt dann
„Freunde konnten nicht geladen werden").
1. Firebase Console → Projekt `tomsdarts` → **Firestore Database** → Tab **Regeln**.
2. Inhalt von `firestore.rules` (Repo-Root) vollständig einfügen → **Veröffentlichen**.
3. Optional im **Regel-Playground** prüfen: `get` auf `profiles/<uid>` angemeldet erlaubt,
   `list` auf `profiles` verweigert.
Alternativ per CLI: `firebase deploy --only firestore:rules` (nutzt `firebase.json`).
Nach jeder Änderung an `firestore.rules` erneut veröffentlichen (seit dem Leaderboard,
ADR-0046, ist `leaderboard/{uid}` enthalten).

**Composite-Index für die Bestenliste** (einmalig, sonst zeigt „Alle" einen Ladefehler):
Collection `leaderboard`, Felder `x01ThreeDartAverage` absteigend + `x01Legs` absteigend
(passend zur Abfrage `x01Legs >= 10`, sortiert nach 3DA absteigend, dann Legs absteigend).
Entweder `firebase deploy --only firestore:indexes` (nutzt `firestore.indexes.json` über
`firebase.json`) oder Console → Firestore → **Indizes** → Composite-Index anlegen. Alternativ
enthält die Fehlermeldung der ersten Abfrage (Logcat, `FAILED_PRECONDITION`) einen direkten
Console-Link zum Anlegen — er nennt genau den benötigten Index, falls der hier beschriebene
nicht passt. Die Freunde-Ansicht braucht keinen Index.

## Offene Fragen

- **Firestore vs. Realtime Database:** Welches Produkt für Live-Match-Sync?
  Prototyping in Phase 7 entscheidet.

- **Disconnect- & Konflikt-Handling:** Wie werden Würf-Events bei Netzwerkabbruch
  / doppelten Eingaben aufgelöst? Race-Conditions?

- **Leaderboard-Metrik & Cheat-Schutz:** Haupt-Kennzahl entschieden: X01-3DA mit
  Mindestanzahl Legs, Checkout-Quote nur angezeigt ([ADR-0044](decisions/0044-online-schicht-umsetzung.md)). Wie stark sollen Cheat-Schutz-Algorithmen sein
  (markieren, ausschließen, Manual-Review)?

- **Identitätsmodell:** Bleibt Google-Email der Anzeigename, oder kann der Nutzer
  einen Custom-Namen setzen? Profil↔Konto-Mapping bei Neugeräten?

- **E-Mail/Passwort später:** Google Sign-In einziger Auth-Provider jetzt; E-Mail/PW
  als Fallback später erwünscht?

- **Kosten & Free-Tier:** Firebase Free-Tier abdeckt die erwartete Last? Ab wann
  zahlungspflichtig?

- **Firebase-SDK im APK:** Entschieden: eine APK, SDK gebündelt, aber lazy — nichts
  initialisiert sich vor dem Login ([ADR-0044](decisions/0044-online-schicht-umsetzung.md)).

- **Ad-Formate / Platzierung:** Wo sollten Ads sichtbar sein (nur in
  Leaderboard-Screen, oder überall im Online-Modus)? Interstitials nach jedem
  Match oder sparsamer?

- **Personalisierte vs. nicht-personalisierte Ads:** Nur personalisierte Ads
  anzeigen (höhere Einnahmen, Consent erforderlich), oder auch non-personalized
  als Fallback?

- **AdMob-SDK im APK:** AdMob-SDK in allen Builds, oder nur für `online`-Flavor?
  (Betrifft Offine-Nutzer-Größe + Test-Komplexität.)
