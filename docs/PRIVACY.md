# TomsDarts — Datenschutzerklärung (Entwurf)

> **Status:** Veröffentlicht unter https://tomsdarts.vercel.app/datenschutz (Quelle:
> `site/datenschutz.html`, Änderungen bitte dort **und** hier nachziehen). Keine Rechtsberatung —
> vor dem Release prüfen lassen. Technischer Hintergrund: [FIREBASE.md](FIREBASE.md), [ADR-0023](decisions/0023-firebase-optionale-online-schicht.md),
> [ADR-0047](decisions/0047-admob-nur-online.md).

**Stand:** 9. Dezember 2026

## 1. Verantwortlicher

Tom Pinter, Amboßweg 40b, 13437 Berlin
E-Mail: tom@pinterhome.de

## 2. Grundsatz: Offline ohne Datenerhebung

TomsDarts ist eine Darts-App, die vollständig offline funktioniert. Im **Offline-Kern** (Spielen,
Spielerprofile, Spielmodi/Einstellungen, Statistik) erhebt die App **keine** personenbezogenen
Daten: Alle Spielstände, Profile, Statistiken und Einstellungen werden ausschließlich lokal auf
deinem Gerät gespeichert und nicht übertragen. Es gibt dort keine Werbung, kein Tracking, keine
Analyse- oder Absturzberichte und keine Netzwerkverbindung.

Lokale Daten kannst du jederzeit in der App löschen oder durch Deinstallation entfernen. Die
Android-Sicherung (Google-Backup) kann lokale App-Daten nach den Einstellungen deines Geräts
sichern. Davon ausgeschlossen ist der lokale Konto-Zustand der Online-Funktionen; enthalten sein
können dagegen die lokal gespeicherte Werbe-Einwilligung (UMP) und Einstellungen des
Werbe-SDK, sofern du die Online-Funktionen genutzt hast.

## 3. Optionale Online-Funktionen (nur nach Anmeldung)

Die Online-Funktionen (Konto, Freunde, Bestenliste) sind **freiwillig**. Erst wenn du dich
aktiv mit Google anmeldest, werden die folgenden Dienste genutzt. Ohne Anmeldung geht keine
Funktion des Offline-Kerns verloren.

### 3.1 Anmeldung (Firebase Authentication, Google-Login)

- **Daten:** E-Mail-Adresse und Konto-ID deines Google-Kontos, eine von Firebase vergebene
  Nutzer-ID (UID) sowie die von Google mitgelieferten Profilangaben (Name, Profilbild-URL);
  technisch bedingt Verbindungsdaten (z. B. IP-Adresse) bei der Anmeldung.
- **Zweck:** Anmeldung und Verwaltung deines Kontos.
- **Rechtsgrundlage:** Art. 6 Abs. 1 lit. b DSGVO (Bereitstellung der von dir gewählten Funktion).

### 3.2 Cloud-Daten (Cloud Firestore)

- **Profil:** Anzeigename (Name des von dir gewählten lokalen Spielers), dein Freundescode
  sowie Zeitstempel (angelegt/aktualisiert). Das öffentliche Kurzprofil (Anzeigename +
  Freundescode) kann jeder angemeldete Nutzer per Einzelabruf über deine Nutzer-ID lesen
  (z. B. für Freundesliste und Anfragen); eine Liste aller Nutzer ist nicht abrufbar.
- **Freunde:** Freundschaftsanfragen und Freundschaften (Nutzer-IDs der Beteiligten,
  Zeitpunkt der Anfrage).
- **Bestenliste (nur mit Schalter „Statistik teilen", standardmäßig aus):** Anzeigename,
  X01-3-Dart-Average, Anzahl X01-Legs, Checkout-Quote, First-9-Average, Zeitpunkt der
  Aktualisierung. Diese Werte sind für andere angemeldete Nutzer sichtbar.
- **Zweck:** Freunde-Funktion und Bestenliste. **Rechtsgrundlage:** Art. 6 Abs. 1 lit. b DSGVO;
  für „Statistik teilen" zusätzlich deine Einwilligung (Art. 6 Abs. 1 lit. a DSGVO), die du
  jederzeit durch Ausschalten widerrufen kannst (der Eintrag wird dann gelöscht).
- Einzelne Spiele/Würfe werden **nicht** hochgeladen.

### 3.3 Werbung (Google AdMob) und Einwilligung (Google UMP)

- Im Online-Bereich (Bestenliste, Freunde) wird ein Werbebanner von **Google AdMob** angezeigt.
  Im Offline-Kern gibt es keine Werbung.
- Vor der ersten Anzeige fragt die App über die **Google User Messaging Platform (UMP)** deine
  Einwilligung ab, sofern gesetzlich erforderlich (z. B. im EWR/UK). **Vor deiner Entscheidung
  werden keine Anzeigen geladen.** Willigst du ein, kann personalisierte Werbung erscheinen;
  lehnst du ab, werden nur nicht personalisierte (bzw. eingeschränkte) Anzeigen ausgespielt.
  Kann die Abfrage nicht durchgeführt werden (z. B. offline), zeigt die App keine Werbung.
- **Daten:** Werbe-ID des Geräts (Android Advertising ID, Berechtigung `AD_ID`), App-Set-ID,
  IP-Adresse (daraus ungefährer Standort), Geräte- und App-Informationen, Interaktionen mit
  Anzeigen (Einblendungen, Klicks) sowie Diagnosedaten des Werbe-SDK.
- **Zweck:** Ausspielung, Messung und ggf. Personalisierung von Werbung, Betrugsprävention.
- **Rechtsgrundlage:** Einwilligung (Art. 6 Abs. 1 lit. a DSGVO, § 25 Abs. 1 TDDDG); nicht
  personalisierte Werbung ggf. berechtigtes Interesse (Art. 6 Abs. 1 lit. f DSGVO).
- **Widerruf:** jederzeit in der App unter Konto › „Datenschutz-Einstellungen (Werbung)". Die
  Werbe-ID kannst du zusätzlich in den Android-Einstellungen zurücksetzen oder löschen.
- Datenschutzhinweise von Google: https://policies.google.com/privacy und
  https://policies.google.com/technologies/partner-sites

## 4. Empfänger, Serverstandort, Drittlandtransfer

Anbieter der Dienste ist Google (Google Ireland Limited, Gordon House, Barrow Street, Dublin 4,
Irland; Muttergesellschaft Google LLC, USA). Firestore-Daten liegen in der Region
**`europe-west3` (Frankfurt am Main)**. Für Firebase Authentication und AdMob kann eine
Verarbeitung in den USA erfolgen; Google ist unter dem EU-US Data Privacy Framework
zertifiziert, ergänzend gelten die Standardvertragsklauseln (Google-Datenverarbeitungsbedingungen).
Es findet **kein Verkauf** von Daten statt.

## 5. Speicherdauer und Löschung

- **Offline-Daten:** bis du sie in der App löschst oder die App deinstallierst.
- **Konto- und Cloud-Daten:** solange dein Konto besteht. Abmelden löscht die Verknüpfung auf
  dem Gerät; ein geteilter Bestenlisten-Eintrag bleibt bestehen, bis du „Statistik teilen"
  ausschaltest oder das Konto löschst.
- **„Konto löschen"** (Konto-Screen): löscht Freundschaften, Anfragen, Freundescode, Profil,
  Bestenlisten-Eintrag und das Anmelde-Konto. Lokale Spieler, Spiele und Statistiken bleiben auf
  dem Gerät erhalten. Alternativ per E-Mail an tom@pinterhome.de.
- **Werbedaten:** Speicherdauer nach den Vorgaben von Google (siehe Google-Datenschutzerklärung).

## 6. Deine Rechte

Du hast nach der DSGVO das Recht auf Auskunft (Art. 15), Berichtigung (Art. 16), Löschung
(Art. 17), Einschränkung der Verarbeitung (Art. 18), Datenübertragbarkeit (Art. 20) und
Widerspruch (Art. 21) sowie das Recht, eine Einwilligung jederzeit mit Wirkung für die Zukunft
zu widerrufen (Art. 7 Abs. 3). Außerdem kannst du dich bei einer Datenschutz-Aufsichtsbehörde
beschweren (Art. 77). Anfragen bitte an tom@pinterhome.de.

## 7. Kinder

Die Online-Funktionen richten sich nicht an Kinder unter 16 Jahren.

## 8. Änderungen

Diese Erklärung wird angepasst, wenn sich Funktionen oder Rechtslage ändern. Es gilt die jeweils
in der App bzw. unter https://tomsdarts.vercel.app/datenschutz veröffentlichte Fassung.

---

## Anhang: Antworten für das Play-Store-Formular „Datensicherheit" (Data Safety)

Arbeitsvorlage für Tom (Play Console › App-Inhalte › Datensicherheit). Gilt für die APK mit
Online-Schicht; erhoben wird nur bei Nutzung der opt-in-Online-Funktionen. Vor dem Ausfüllen mit
Googles aktueller AdMob-Data-Safety-Anleitung abgleichen
(https://developers.google.com/admob/android/privacy/play-data-disclosure).

**Allgemein**

| Frage | Antwort |
|---|---|
| Erhebt oder teilt die App Nutzerdaten? | Ja (nur Online-Funktionen) |
| Daten bei der Übertragung verschlüsselt? | Ja (HTTPS/TLS) |
| Können Nutzer die Löschung ihrer Daten anfordern? | Ja — in der App („Konto löschen") und per E-Mail; Web-Link: https://tomsdarts.vercel.app/konto-loeschen |
| Erhebung optional? | Konto/Freunde/Bestenliste: optional; Werbedaten: im Online-Bereich erforderlich (mit UMP-Einwilligung, wo vorgeschrieben) |

**Datentypen**

| Kategorie › Datentyp | Erhoben | Geteilt | Zweck | Quelle |
|---|---|---|---|---|
| Personenbezogene Daten › E-Mail-Adresse | Ja | Nein | App-Funktionalität, Kontoverwaltung | Firebase Auth |
| Personenbezogene Daten › Nutzer-IDs (Firebase-UID, Google-Konto-ID) | Ja | Nein | App-Funktionalität, Kontoverwaltung | Firebase Auth/Firestore |
| Personenbezogene Daten › Name (Anzeigename) | Ja | Nein | App-Funktionalität (Freunde, Bestenliste) | Firestore |
| App-Aktivität › Sonstige nutzergenerierte Inhalte (Freundescode, Freundschaften) | Ja | Nein | App-Funktionalität | Firestore |
| App-Aktivität › Sonstige Aktionen (Spielstatistik für die Bestenliste, opt-in) | Ja | Nein | App-Funktionalität | Firestore |
| App-Aktivität › App-Interaktionen (Anzeigen-Einblendungen/-Klicks) | Ja | Ja (Google) | Werbung/Marketing, Analysen | AdMob |
| Standort › Ungefährer Standort (aus IP-Adresse) | Ja | Ja (Google) | Werbung/Marketing, Betrugsprävention | AdMob |
| Geräte- oder andere IDs (Werbe-ID, App-Set-ID) | Ja | Ja (Google) | Werbung/Marketing, Analysen, Betrugsprävention | AdMob |
| App-Info und -Leistung › Absturzprotokolle, Diagnosedaten | Ja | Ja (Google) | Werbung (SDK-Diagnose), Betrugsprävention | AdMob |

**Nicht erhoben:** Finanzinfos, Gesundheit, Nachrichten, Fotos/Videos, Audio, Dateien,
Kalender, Kontakte, Websuchverlauf, genauer Standort. Kein Firebase Analytics, kein Crashlytics.

**Hinweis Werbe-ID:** Die App deklariert die Berechtigung `com.google.android.gms.permission.AD_ID`
(über das AdMob-SDK) → in der Play Console unter „Werbe-ID" mit „Ja, für Werbung" angeben.
