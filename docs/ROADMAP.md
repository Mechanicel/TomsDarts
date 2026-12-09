# TomsDarts — Roadmap (Bau-Checkliste)

> Diese Datei ist der **Taktgeber** für den Bau von TomsDarts. Der Orchestrator
> arbeitet sie von oben nach unten ab und baut sie in Paketen — unabhängige, dateidisjunkte Aufgaben auch parallel (siehe
> Arbeitsmodell in `../CLAUDE.md`).
>
> **Konvention:** Ein Punkt = ein Einzeiler; zusammenhängende Punkte dürfen
> als ein Paket/PR gebaut werden ([ADR-0043](decisions/0043-schlanker-workflow.md)). Je Zeile **max. ein Einzeiler + ein Link** — keine mehrzeilige Prosa.
> Kompakte Änderungseinträge stehen im [CHANGELOG](CHANGELOG.md), bewusste
> Entscheidungen in den [ADRs](decisions/README.md), zurückgestellte Ideen im
> [BACKLOG](BACKLOG.md).

---

## Status: Setup

- [x] GitHub-Repo angelegt (`Mechanicel/TomsDarts`)
- [x] Android Studio installiert (Standard-Setup)
- [x] Kotlin/Compose-Gerüst per Wizard erzeugt (Empty Activity / Compose, Kotlin DSL)
- [x] Gerüst ins geklonte Repo `Tom_Darts` migriert; `.gitignore` zusammengeführt
- [x] Gradle-Sync + `Make Project` erfolgreich (BUILD SUCCESSFUL)
- [x] App läuft auf echtem Gerät (Samsung S25 / SM-S931B, Wireless Debugging)
- [x] Agent-Setup migriert und auf Android angepasst (Orchestrator-Loop + 6 Rollen)
- [x] Android-Gerüst committen + nach `main` mergen → [CHANGELOG](CHANGELOG.md#setup)
- [x] Echte Gradle-Befehle in `CLAUDE.md` + Agents eintragen → [CHANGELOG](CHANGELOG.md#setup)
- [x] Tech-Stack-Abschnitt in `CLAUDE.md` ergänzen → [CHANGELOG](CHANGELOG.md#setup)
- [x] Projekt-Checkliste ins Repo übernehmen → [CHANGELOG](CHANGELOG.md#setup)

---

## Phase 1 — Fundament ✅ vollständig abgeschlossen

- [x] Room-Dependencies + KSP über Versionskatalog einrichten → [ADR-0009](decisions/0009-persistenz-tech.md)
- [x] Schema-Export aktivieren + Schema-JSON v1 committen → [ADR-0009](decisions/0009-persistenz-tech.md)
- [x] `@Database`-Klasse `TomsDartsDatabase` (version 1) anlegen → [ADR-0008](decisions/0008-datenmodell-entscheidungen.md)
- [x] Entities `Match`/`Leg`/`Turn`/`Throw` → [ADR-0007](decisions/0007-datenmodell-room.md)
- [x] Cross-Ref-Entity `MatchPlayer` (matchId/playerId/position) → [ADR-0008](decisions/0008-datenmodell-entscheidungen.md)
- [x] DAOs im `PlayerDao`-Stil (Match/Leg/Turn/Throw/MatchPlayer) → [ADR-0007](decisions/0007-datenmodell-room.md)
- [x] FK-/onDelete-Strategie (CASCADE/SET_NULL/RESTRICT) + Indizes → [ADR-0008](decisions/0008-datenmodell-entscheidungen.md)
- [x] `PlayerRepository` + `MatchRepository` (regelfreie DAO-Wrapper) → [ADR-0011](decisions/0011-repository-di-schicht.md)
- [x] `PlayerDao` um `update`/`delete`/`observeAll(): Flow` erweitern → [ADR-0011](decisions/0011-repository-di-schicht.md)
- [x] DB-Singleton + manuelles DI `AppContainer` (kein Hilt) → [ADR-0011](decisions/0011-repository-di-schicht.md)
- [x] Datenschicht-Tests host-seitig (Robolectric + In-Memory-Room) → [ADR-0010](decisions/0010-test-strategie-datenschicht.md)
- [x] `ProfileViewModel` + sealed `ProfileUiState`/`ProfileDialog` → [ADR-0012](decisions/0012-ui-viewmodel-schicht.md)
- [x] `ProfileScreen`/`PlayerListItem`/`ProfileDialogs` (Spieler-CRUD-UI) → [ADR-0012](decisions/0012-ui-viewmodel-schicht.md)
- [x] App-Plumbing `TomsDartsApp` + `MainActivity` zeigt Profil-Screen → [ADR-0012](decisions/0012-ui-viewmodel-schicht.md)

---

## Phase 2 — Kern-Gameplay (erste spielbare Scheibe)

- [x] Strategie-Interface `GameMode<S>` + Value-Objekte (`Dart`/`GameConfig`/`DartOutcome`) → [ADR-0013](decisions/0013-spielmodi-domaenenlogik.md)
- [x] `X01Mode` (startScore-agnostisch, Double-Out, Bust/Checkout, Leg-Sieg) → [ADR-0013](decisions/0013-spielmodi-domaenenlogik.md)
- [x] Pure Eingabe-Logik `DartInputState` + `DartModifier` + Label-Funktionen → [ADR-0003](decisions/0003-eingabe-ziffernblock.md)
- [x] Compose-`DartKeypad` (stateless/stateful, `rememberSaveable`-Saver) → [ADR-0003](decisions/0003-eingabe-ziffernblock.md)
- [x] Pure `LegEngine<S>` (Aufnahme-Bündelung, Bust-Revert, Sofort-Checkout, `undoLastDart`) → [ADR-0014](decisions/0014-spiel-engine-eingabe-kopplung.md)
- [x] `GameViewModel` koppelt Keypad ↔ Engine, throw-level-Persistenz → [ADR-0014](decisions/0014-spiel-engine-eingabe-kopplung.md)
- [x] `MatchDao`/`LegDao` `@Update` statt `@Insert(REPLACE)` (CASCADE-Schutz) → [ADR-0014](decisions/0014-spiel-engine-eingabe-kopplung.md)
- [x] `GameScreen` (Scoreboard, Bust-Banner, Won-Panel) + MainActivity-State-Switch → [ADR-0014](decisions/0014-spiel-engine-eingabe-kopplung.md)
- [x] Pure `MatchEngine<S>` (Werfer-Wechsel, Leg-/Set-/Match-Ende, Starter-Rotation) → [ADR-0015](decisions/0015-mehrspieler-match-legs-sets.md)
- [x] `GameViewModel` treibt `MatchEngine`, Mehrspieler-Persistenz (`MatchPlayer` + Legs) → [ADR-0015](decisions/0015-mehrspieler-match-legs-sets.md)
- [x] `GameUiState` Mehrspieler (`PlayerScoreUi`, `Playing`/`LegWon`/`MatchWon`) → [ADR-0015](decisions/0015-mehrspieler-match-legs-sets.md)
- [x] Mehrspieler-Scoreboard-UI `MatchScoreboard`/`PlayerScoreCard` → [ADR-0015](decisions/0015-mehrspieler-match-legs-sets.md)
- [x] Profil-Auswahlmodus (CAB + FAB „Match starten", ≥ 2 Spieler) → [ADR-0015](decisions/0015-mehrspieler-match-legs-sets.md)
- [x] Auf echtem Gerät (S25) testen → [CHANGELOG](CHANGELOG.md#geräte-test-phase-2-s25)

---

## Phase 3 — Konfigurierbarkeit

- [x] Spiel-Setup-Screen: Startpunkte (301/501/701) wählbar → [ADR-0018](decisions/0018-setup-screen-startpunkt.md)
- [x] Spiel-Setup-Screen: Double-Out an/aus → [ADR-0018](decisions/0018-setup-screen-startpunkt.md)
- [x] Spiel-Setup-Screen: Anzahl Legs/Sets („Best of X") → [ADR-0018](decisions/0018-setup-screen-startpunkt.md)
- [x] Spiel-Setup-Screen: Spieleranzahl → [ADR-0019](decisions/0019-setup-teilnehmerverwaltung.md)

---

## Phase 3.5 — X01-Feinschliff ✅ vollständig abgeschlossen

- [x] Letzte Aufnahme (geworfene Pfeile des letzten Zugs) im Spiel-Screen anzeigen → [CHANGELOG](CHANGELOG.md#phase-35--x01-feinschliff)
- [x] Checkout-Vorschlag für Rest ≤ 170 (Double-Out) im Spiel-Screen anzeigen → [CHANGELOG](CHANGELOG.md#phase-35--x01-feinschliff)

---

## Bugfixes / Robustheit ✅ vollständig abgeschlossen

- [x] Setup-Teilnehmer: Reorder-Button-Feedback landet nach Swap auf deaktiviertem Button (Ripple/Highlight) → [ADR-0019](decisions/0019-setup-teilnehmerverwaltung.md#verfeinerung-rekompositions-strategie-positions-stabil)
- [x] Spieler mit Match-Historie löschbar machen (Lösch-Strategie festlegen: CASCADE / SET_NULL / RESTRICT+Hinweis) → [ADR-0020](decisions/0020-spieler-loeschen-set-null.md)
- [x] Undo über abgeschlossene Aufnahmen/Spielerwechsel ermöglichen → [ADR-0021](decisions/0021-undo-cross-turn-replay.md)

---

## UX-Feinschliff (Nutzer-Feedback)

- [x] Kontrollpause nach dem 3. Dart (Auto-Pause + „Weiter", Undo bricht ab) → [ADR-0026](decisions/0026-turn-review-kontrollpause.md)
- [x] Undo im Gewonnen-Zustand (Leg-/Match-gewonnen) ermöglichen → [ADR-0027](decisions/0027-undo-im-gewonnen-zustand.md)

---

## Phase 4 — Weitere Spielmodi ✅ vollständig abgeschlossen

- [x] Cricket → [ADR-0024](decisions/0024-standard-cricket-katalog-modus.md)
- [x] Around the Clock → [ADR-0025](decisions/0025-around-the-clock-katalog-modus.md)
- [x] Shanghai → [ADR-0029](decisions/0029-shanghai-katalog-modus.md)
- [x] Count Up / High Score → [ADR-0030](decisions/0030-count-up-katalog-modus.md)
- [x] Killer → [ADR-0032](decisions/0032-killer-sechster-katalog-modus.md)

---

## Phase 5 — Analytics ✅ vollständig abgeschlossen

- [x] Auswertungs-Queries auf throw-level-Daten → [ADR-0034](decisions/0034-analytics-datenzugriff.md)
- [x] Kennzahlen: 3-Dart-Average, First-9-Average, Checkout-Quote, Trefferverteilung → [ADR-0035](decisions/0035-analytics-kennzahlen-definitionen.md)
- [x] Sequenz-/Reihenfolge-Auswertungen → [ADR-0036](decisions/0036-analytics-sequenz-auswertungen.md)
- [x] Analytics-Screens (pro Spieler / pro Match) → [ADR-0037](decisions/0037-analytics-screens.md)

---

## Phase 6 — Delight-Schicht ✅ vollständig abgeschlossen

- [x] Datengetriebenes Trigger-/Animations-System (Bedingung → Animation/Text) → [ADR-0006](decisions/0006-delight-schicht.md), [ADR-0038](decisions/0038-delight-trigger-system.md)
- [x] Stumme Vollbild-Animationen, Auto-Dismiss → [ADR-0006](decisions/0006-delight-schicht.md), [ADR-0039](decisions/0039-delight-overlay.md)
- [x] App-Einstellungen-Grundgerüst (lokal) mit Schalter „Feier-Animationen" → [ADR-0038](decisions/0038-delight-trigger-system.md), [ADR-0040](decisions/0040-app-einstellungen-datastore.md)
- [x] Trigger: 180, Waschmaschine, Rentnerdreieck → [ADR-0006](decisions/0006-delight-schicht.md), [ADR-0041](decisions/0041-produkt-trigger-180-waschmaschine-rentnerdreieck.md)
- [x] Weitere Trigger (Madhaus, Bull, Ton, …) ergänzbar machen → [ADR-0006](decisions/0006-delight-schicht.md), [ADR-0042](decisions/0042-weitere-trigger-madhouse-bull-ton.md)

---

## Phase 7 — Online (Firebase, opt-in)

- [x] Firebase-Projekt in der Console anlegen + `google-services.json` versionieren → [FIREBASE](FIREBASE.md#projekt-setup-firebase-console)
- [x] Gradle-Einbindung (BoM, google-services-Plugin, ohne Feature-Code) → [ADR-0044](decisions/0044-online-schicht-umsetzung.md)
- [x] Firebase Auth: Google Sign-In mit Konto-Screen Login/Logout (strikt opt-in) → [ADR-0044](decisions/0044-online-schicht-umsetzung.md)
- [x] Konto ↔ lokales Profil verknüpfen (Mapping + globaler Anzeigename) → [ADR-0044](decisions/0044-online-schicht-umsetzung.md)
- [x] Firestore-Grundgerüst: Nutzer-Dokumente + Security Rules → [ADR-0045](decisions/0045-firestore-datenmodell-freunde.md)
- [x] Firestore Security Rules in der Console veröffentlichen (Tom) → [FIREBASE](FIREBASE.md#security-rules-veröffentlichen)
- [x] Freunde-Datenmodell + Anfragen (senden/annehmen/ablehnen) → [ADR-0045](decisions/0045-firestore-datenmodell-freunde.md)
- [x] Freunde-Screen (Liste, hinzufügen per Code, entfernen) → [ADR-0045](decisions/0045-firestore-datenmodell-freunde.md)
- [x] Stats-Upload: lokale Kennzahlen ins Cloud-Profil syncen (opt-in) → [ADR-0046](decisions/0046-leaderboard-stats-upload.md)
- [x] Globales Leaderboard: Aggregation + Abfrage (Backend-Seite) → [ADR-0046](decisions/0046-leaderboard-stats-upload.md)
- [x] Leaderboard-Composite-Index anlegen + Rules neu veröffentlichen (Tom) → [FIREBASE](FIREBASE.md#security-rules-veröffentlichen)
- [x] Leaderboard-Screen (global + Umschalter „Freunde") → [ADR-0046](decisions/0046-leaderboard-stats-upload.md)
- [x] AdMob-Werbung, nur im Online-Modus (Offline-Kern werbefrei) → [ADR-0047](decisions/0047-admob-nur-online.md)
- [x] API-Key in der Google Cloud Console einschränken (Android-Apps + Paketname/SHA, nur benötigte APIs) → [FIREBASE](FIREBASE.md#projekt-setup-firebase-console)
- [ ] Play-App-Signing-SHA in Firebase + API-Key eintragen (sobald App in der Play Console) → [FIREBASE](FIREBASE.md#projekt-setup-firebase-console)
- [x] AdMob: DSGVO-Nachricht veröffentlichen (mit „Nicht einwilligen“)
- [ ] AdMob: Zahlungsprofil vervollständigen (Tom) → [FIREBASE](FIREBASE.md#werbung-monetarisierung)
- [ ] App Check mit Play Integrity einrichten → [FIREBASE](FIREBASE.md#projekt-setup-firebase-console)
- [x] Release-SHA in Firebase + API-Key eintragen (Upload-Keystore) → [FIREBASE](FIREBASE.md#projekt-setup-firebase-console)
- [x] Datenschutz-Doku nachziehen (Privacy Policy, Play-Store-Data-Safety) → [PRIVACY](PRIVACY.md)
- [x] Echte AdMob-App-/Anzeigen-IDs eintragen (nur Release-Build) → [FIREBASE](FIREBASE.md#werbung-monetarisierung)
- [x] Datenschutzerklärung, Kontolöschung + Impressum hosten (Vercel, `site/`) → [PRIVACY](PRIVACY.md)
- [ ] Play-Console-Formular „Datensicherheit" ausfüllen (Tom, Vorlage in PRIVACY.md) → [PRIVACY](PRIVACY.md)

---

## Release (Play Store)

- [x] Eigenes App-Icon (Adaptive Icon + Monochrom-Ebene, Bitmap-Mipmaps entfernt) → [RELEASE](RELEASE.md#app-icon-und-store-grafiken)
- [x] Store-Grafiken in `store/` (Icon 512×512, Feature-Grafik 1024×500, SVG-Quellen) → [RELEASE](RELEASE.md#app-icon-und-store-grafiken)
- [x] Release-Signierung über Gradle-Properties/Umgebungsvariablen (ohne Geheimnisse im Repo) → [RELEASE](RELEASE.md#signierung-und-build)
- [x] Store-Texte + vorbereitete Play-Console-Antworten → [RELEASE](RELEASE.md#store-eintrag-deutsch)
- [ ] Signing-Properties setzen + signiertes AAB bauen (Tom) → [RELEASE](RELEASE.md#signierung-und-build)
- [ ] Telefon-Screenshots für den Store-Eintrag (Tom) → [RELEASE](RELEASE.md#ablauf-bis-zur-veröffentlichung)
- [ ] `app-ads.txt` auf https://tomsdarts.vercel.app für die AdMob-App-Verifizierung → [FIREBASE](FIREBASE.md#werbung-monetarisierung)
- [ ] Geschlossener Test (≥ 12 Tester, 14 Tage) → Produktionszugriff beantragen (Tom) → [RELEASE](RELEASE.md#testpflicht-für-neue-private-entwicklerkonten)
