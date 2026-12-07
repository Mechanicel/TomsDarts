# 0044 — Online-Schicht: Umsetzung (eine APK lazy, Google-Login, Konto↔Profil, Leaderboard-Metrik)

**Status:** Akzeptiert

## Kontext

[ADR-0023](0023-firebase-optionale-online-schicht.md) legt fest, *dass* Firebase eine strikt
optionale Zusatzschicht ist. Offen waren u.a. (siehe [FIREBASE](../FIREBASE.md#offene-fragen)):
SDK in jeder APK oder Flavor-Trennung, Haupt-Kennzahl des Leaderboards, Umfang von Phase 7 und
wie das Konto mit den lokalen Profilen verbunden wird. Tom hat im Dezember 2026 entschieden.

## Entscheidung

1. **Eine APK, lazy.** Firebase- (und später AdMob-)SDKs sind in jeder APK gebündelt, es gibt
   keinen Offline-Flavor. Bis zum aktiven Login wird nichts davon initialisiert:
   - Der `FirebaseInitProvider` ist per `tools:node="remove"` aus dem Manifest entfernt;
     `FirebaseApp` wird erst im `FirebaseAuthGateway` beim ersten Zugriff aufgebaut.
   - Gate ist der lokale Konto-Zustand (`AccountLocalStore`, DataStore-Datei `account`): Nur wenn
     dort ein Konto steht oder der Nutzer „Mit Google anmelden" tippt, wird das `AuthGateway`
     angefasst. Offline-Nutzer lösen keine Firebase-Initialisierung und keinen Netzzugriff aus
     (abgesichert in `AppContainerTest`, `AccountRepositoryTest`, `AccountViewModelTest`).
   - Kein Analytics/Crashlytics: `releaseRuntimeClasspath` enthält keine Analytics-/
     Measurement-/Crashlytics-Artefakte (geprüft per `./gradlew :app:dependencies`).
2. **Google-Login über den Credential Manager** mit `GetSignInWithGoogleOption` (expliziter
   Button) und der Web-Client-ID (`R.string.default_web_client_id`) als `serverClientId`. Der
   Credential Manager braucht einen Activity-Context: Der Konto-Screen reicht ihn an das
   ViewModel durch, das ihn nur für die Dauer der Anfrage hält. Konto löschen fordert vorher
   ein frisches Google-Token an (Firebase verlangt eine frische Anmeldung). Feste Reihenfolge:
   Re-Authentifizierung → Cloud-Daten (`CloudDataCleaner`, bis zum Firestore-Grundgerüst ein
   No-op) → Auth-Nutzer → lokaler Zustand; scheitert die Re-Authentifizierung, bleiben die
   Cloud-Daten unangetastet.
   Lokale Spieler, Matches und Statistiken bleiben immer erhalten.
3. **Architektur:** Paket `online/` mit SDK-freien Interfaces (`AuthGateway`,
   `GoogleIdTokenSource`, `CloudDataCleaner`) und Firebase-/Credential-Manager-Implementierungen;
   verdrahtet lazy im `AppContainer`. Einstieg in den Konto-Screen nur über die Einstellungen
   (Abschnitt „Online (optional)") — nie erzwungen.
4. **Konto ↔ lokales Profil:** Der Nutzer wählt einen lokalen Spieler als „mein Profil"; die
   Zuordnung liegt lokal im DataStore (keine Room-Migration). Globaler Anzeigename = Name des
   verknüpften Spielers (folgt Umbenennungen automatisch). Logout und Kontowechsel lösen die
   Verknüpfung; ein gelöschter Spieler gilt als „kein Profil gewählt".
5. **Leaderboard (späteres Paket):** Haupt-Ranking = X01-3-Dart-Average mit Mindestanzahl Legs;
   die Checkout-Quote wird angezeigt, aber nicht gerankt. Keine Cloud Functions (Spark-Tarif).
6. **Online-Match zurückgestellt:** Die vier Online-Match-Punkte sind aus der Roadmap ins
   [BACKLOG](../BACKLOG.md#firebase--online-phase-7--offene-entscheidungen-tom) gewandert.

## Konsequenzen

- Größere APK auch für Offline-Nutzer; dafür ein Build und keine Flavor-Testmatrix.
- Firebase BoM 34.19.0 statt 35.x: Firebase Auth 25 und `googleid` 1.2.x sind mit Kotlin-Metadaten
  2.4 gebaut, die der Projekt-Compiler (Kotlin 2.2.10) nicht lesen kann; `googleid` daher 1.1.1.
  Beim nächsten Kotlin-Update anheben.
- Firestore ist eingebunden, aber noch ungenutzt; Security Rules müssen vor dem ersten
  Firestore-Zugriff in der Console veröffentlicht werden (Roadmap-Punkt für Tom).
- `datastore/account.preferences_pb` ist von Cloud-Backup und Geräte-Transfer ausgeschlossen
  (`backup_rules.xml`, `data_extraction_rules.xml`). Zusätzlich gleicht der Konto-Screen beim
  Öffnen das lokale Konto mit `currentUser` ab und meldet lokal ab, wenn sie nicht passen.
