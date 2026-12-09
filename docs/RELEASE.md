# TomsDarts — Release (Google Play)

> Alles für den Weg in den Play Store: Grafiken, Signierung, Store-Texte und vorbereitete
> Antworten für die Play Console. Datenschutz-Details stehen in [PRIVACY.md](PRIVACY.md),
> die Online-Schicht in [FIREBASE.md](FIREBASE.md).

**Stand:** 9. Dezember 2026 · Version `1.0.0` (versionCode `1`)

## Ablauf bis zur Veröffentlichung

1. Signing-Properties setzen (unten) und `./gradlew bundleRelease` bauen.
2. Play Console: App anlegen (Deutsch, App, kostenlos), Store-Eintrag und „App-Inhalte" mit den
   Texten/Antworten unten füllen, Grafiken aus `store/` hochladen, **mind. 2 Telefon-Screenshots**
   vom Gerät ergänzen (noch nicht im Repo).
3. **Geschlossener Test** mit dem AAB starten (Pflicht für neue private Entwicklerkonten, siehe
   unten), Play App Signing aktiv lassen (Standard).
4. Nach dem ersten Upload: SHA-1/SHA-256 des **App-Signaturschlüssels** (Play Console › Testen und
   veröffentlichen › Einrichtung › App-Integrität) in Firebase und beim API-Key eintragen, sonst
   scheitern Login/Firestore in Play-Installationen ([FIREBASE](FIREBASE.md#projekt-setup-firebase-console)).
5. Nach 14 Tagen Test: Produktionszugriff beantragen, dann Release in „Produktion".

Für jedes weitere Hochladen muss `versionCode` in `app/build.gradle.kts` steigen.

## App-Icon und Store-Grafiken

- **Launcher-Icon:** Adaptive Icon (`mipmap-anydpi/ic_launcher*.xml`) mit Vektor-Vordergrund,
  Hintergrundfarbe `@color/ic_launcher_background` (#1B1B1A) und Monochrom-Ebene für Themed Icons
  (Android 13+). Keine Bitmap-Mipmaps mehr nötig, da minSdk 26 = Adaptive-Icon-Mindest-API.
- **Store:** `store/icon-512.png` (512×512, 32-bit PNG, vollflächig, Play maskiert selbst) und
  `store/feature-graphic-1024x500.png` (1024×500, 24-bit PNG ohne Alpha).
- **Quelle:** `store/src/build_assets.py` (nur Python-Standardbibliothek) definiert das Motiv einmal
  und schreibt Vektor-Drawables + SVG-Quellen (`store/src/*.svg`); `--render` erzeugt die PNGs per
  Headless-Chrome und prüft Größe/Farbtyp. Motiv ändern → Skript anpassen, nicht die XML/SVG direkt:

```sh
python store/src/build_assets.py --render
```

## Signierung und Build

Upload-Keystore: `C:\Users\tommi\keystores\tomsdarts-upload.jks`, Alias `upload` — **außerhalb des
Repos**, Passwörter nie committen. `app/build.gradle.kts` liest vier Werte aus Gradle-Properties oder
gleichnamigen Umgebungsvariablen; fehlt einer, bleibt der Release-Build unsigniert (baut trotzdem).

In `C:\Users\tommi\.gradle\gradle.properties` (Benutzerebene, nicht die Projektdatei):

```properties
TOMSDARTS_UPLOAD_STORE_FILE=C:/Users/tommi/keystores/tomsdarts-upload.jks
TOMSDARTS_UPLOAD_STORE_PASSWORD=...
TOMSDARTS_UPLOAD_KEY_ALIAS=upload
TOMSDARTS_UPLOAD_KEY_PASSWORD=...
```

Pfad mit **Schrägstrichen** schreiben — Backslashes sind in `.properties`-Dateien Escape-Zeichen.

```sh
./gradlew bundleRelease
```

Ergebnis: `app/build/outputs/bundle/release/app-release.aab`. Signatur prüfen:
`keytool -printcert -jarfile app/build/outputs/bundle/release/app-release.aab` (zeigt das
Upload-Zertifikat; ohne Properties: „Not a signed jar file").

## Store-Eintrag (Deutsch)

**App-Name** (24/30): `TomsDarts – Darts zählen`

**Kurzbeschreibung** (74/80):
`Darts zählen für X01, Cricket & mehr – offline, ohne Konto, mit Statistik.`

**Vollständige Beschreibung** (1.665/4.000):

```text
TomsDarts zählt deine Darts-Spiele – komplett offline, ohne Konto und ohne Werbung im Spiel.

Trag jeden Dart über das große Eingabefeld ein: TomsDarts rechnet die Restpunkte, erkennt Bust, Legs und Sets und führt euch durchs Match. Vertippt? Mit Undo nimmst du den letzten Dart zurück. Spieler, Spielstände und Statistiken bleiben auf deinem Gerät.

SPIELMODI
• X01: 301, 501 oder 701, wahlweise mit Double-Out, über Legs und Sets
• Cricket
• Around the Clock
• Shanghai
• Count Up
• Killer

STATISTIK
• 3-Dart-Average, First-9-Average, Checkout-Quote und höchster Checkout
• Trefferverteilung nach Feld und Ring (Single, Double, Triple)
• Wurfmuster: häufigste Aufnahmen, erster Dart, Punkte je Dart-Position
• Auswertung pro Spieler und pro Match, Leg für Leg

KLEINE FEIERN
Bei besonderen Würfen wie 180, Ton, Bull-Finish, Madhouse, Waschmaschine oder Rentnerdreieck gibt es eine kurze, stumme Animation. Wer lieber ungestört spielt, schaltet sie in den Einstellungen aus.

OFFLINE ZUERST
• Alle Spielfunktionen laufen ohne Internetverbindung
• Kein Konto nötig, kein Tracking, keine Werbung beim Spielen
• Deine Daten werden nur lokal gespeichert

ONLINE NUR, WENN DU WILLST
Optional meldest du dich mit deinem Google-Konto an und kannst dann
• Freunde per Freundescode hinzufügen
• an der Bestenliste teilnehmen – deine X01-Kennzahlen werden nur geteilt, wenn du „Statistik teilen" einschaltest
Im Online-Bereich (Freunde, Bestenliste) wird ein Werbebanner angezeigt; vorher fragt die App nach deiner Einwilligung, wo das vorgeschrieben ist. Konto und Online-Daten kannst du jederzeit in der App löschen.

Datenschutz: https://tomsdarts.vercel.app/datenschutz
```

| Feld | Wert |
|---|---|
| App oder Spiel | App |
| Kategorie | **Sport** |
| E-Mail (Kontakt) | tom@pinterhome.de |
| Website | https://tomsdarts.vercel.app |
| Datenschutzerklärung | https://tomsdarts.vercel.app/datenschutz |
| Konto löschen (Datensicherheit) | https://tomsdarts.vercel.app/konto-loeschen |
| Grafiken | `store/icon-512.png`, `store/feature-graphic-1024x500.png` |

## Play Console › App-Inhalte (vorbereitete Antworten)

- **Datenschutzerklärung:** https://tomsdarts.vercel.app/datenschutz
- **App-Zugriff:** „Alle oder einige Funktionen sind eingeschränkt" mit Anleitung ohne Zugangsdaten:
  *„Alle Spiel-, Profil- und Statistikfunktionen sind ohne Anmeldung nutzbar. Nur der optionale
  Online-Bereich (Einstellungen › Konto › Mit Google anmelden; danach Freunde und Bestenliste)
  braucht ein Google-Konto – jedes beliebige Google-Konto funktioniert, ein Testkonto ist nicht
  nötig."*
- **Werbung:** **Ja** — Banner (Google AdMob) nur im Online-Bereich (Freunde, Bestenliste), nicht im
  Offline-Kern.
- **Inhaltseinstufung (IARC):** Kategorie „Alle anderen App-Typen". Gewalt, Sexualität, Angst,
  Sprache, Drogen/Alkohol/Tabak, Glücksspiel (auch simuliert), Kriminalität: **Nein**. Nutzer können
  miteinander interagieren: **Ja, eingeschränkt** — angemeldete Nutzer sehen Anzeigenamen,
  Freundescodes und (opt-in) X01-Kennzahlen anderer; **kein Chat**, keine Freitext-Nachrichten,
  keine Bilder. Standort teilen: Nein. Digitale Käufe: Nein. Unbeschränkter Webzugriff: Nein.
  Erwartet: USK 0 / PEGI 3 mit Hinweis „Nutzer interagieren".
- **Zielgruppe und Inhalte:** Empfehlung **„18 und älter"**; Frage „spricht die App Kinder an?":
  **Nein**. Begründung: Werbung (AdMob, ggf. personalisiert nach UMP-Einwilligung) und Online-Konten
  ohne Jugendschutz-Einstellungen; mit 18+ gelten weder Familienrichtlinien noch Teen-Vorgaben für
  Anzeigen. 16–17 wäre mit der Datenschutzerklärung vereinbar (Online ab 16), bräuchte aber eine
  Anzeigen-Inhaltsstufe „T" im Code (`RequestConfiguration.setMaxAdContentRating`) — erst bei Bedarf.
- **Werbe-ID:** Ja, für Werbung (Berechtigung `AD_ID` über das AdMob-SDK).
- **Datensicherheit:** Tabelle im Anhang von [PRIVACY.md](PRIVACY.md#anhang-antworten-für-das-play-store-formular-datensicherheit-data-safety).
- **Nachrichten-App:** Nein. **Gesundheits-Apps:** Nein (keine Gesundheitsfunktionen).
  **Finanzfunktionen:** Keine. **Behörden-App:** Nein.

## Testpflicht für neue private Entwicklerkonten

Private Entwicklerkonten, die nach dem 13.11.2023 angelegt wurden, müssen vor dem Produktionszugriff
einen **geschlossenen Test mit mindestens 12 Testern** durchführen, die **14 Tage ununterbrochen**
angemeldet bleiben. Erst danach lässt sich in der Play Console der Produktionszugriff beantragen
(mit Fragen zum Testverlauf). Tester per E-Mail-Liste oder Google Group einladen; sie installieren
über den Opt-in-Link aus dem Play Store.

## app-ads.txt (AdMob)

`site/app-ads.txt` liegt unter https://tomsdarts.vercel.app/app-ads.txt (Publisher `pub-5059424171471768`).
AdMob prüft die Datei über die **Website im Play-Store-Eintrag** – dort muss
`https://tomsdarts.vercel.app` als Entwickler-Website stehen. Danach in AdMob unter Apps ›
„app-ads.txt“ die Prüfung anstoßen.
