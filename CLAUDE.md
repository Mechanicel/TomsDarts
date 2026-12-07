# TomsDarts — Claude Code Context

## Projekt auf einen Blick
**TomsDarts** ist eine **native Android-App**: eine lokale, vollständig **offline lauffähige, konfigurierbare Darts-App**.
- **Offline-Kern garantiert:** Alle Kernfunktionen laufen vollständig offline; Kerndaten bleiben auf dem Gerät (Room).
- **Online strikt optional (opt-in):** Firebase-Features (Login, Online-Multiplayer, Leaderboards, Freunde) sind reine Zusatzschicht; ohne Konto geht kein Feature verloren (→ docs/FIREBASE.md, docs/decisions/0023-firebase-optionale-online-schicht.md).
- **Offline-Kern werbe- und trackingfrei:** Keine Tracking-/Analytics-Abhängigkeiten im Offline-Kern; Werbung (Google AdMob, inkl. Ad-Tracking) nur im opt-in-Online-Modus (→ docs/FIREBASE.md, ADR-0023).
- Keine Netzwerkpflicht: Der Offline-Kern funktioniert ohne jede Verbindung; nur die opt-in-Online-Features brauchen Netz.

## Tech-Stack
- **Kotlin** + **Jetpack Compose** (UI)
- **Gradle mit Kotlin DSL** (`*.gradle.kts`), Gradle-Wrapper im Repo (`./gradlew`)
- **minSdk 26**
- **applicationId** `com.mechanicel.tomsdarts`
- **Persistenz: Room** (lokale DB, eingebunden über KSP; Schema-Export aktiv unter `app/schemas/`)
- **Einstellungen: DataStore Preferences** (lokal; App-weite Schalter, Room bleibt Source of Truth für Spieldaten → ADR-0040)
- **Datenschicht-Tests:** host-seitig mit Robolectric + In-Memory-Room über `./gradlew test` (kein Emulator nötig)

## Build-, Test- & Lint-Befehle
| Zweck | Befehl |
|---|---|
| Build (Debug-APK) | `./gradlew assembleDebug` |
| Auf Gerät installieren | `./gradlew installDebug` |
| Unit-Tests (JVM) | `./gradlew test` |
| Instrumented-Tests | `./gradlew connectedAndroidTest` |
| Lint | `./gradlew lint` |
| Voller Check (Build + Tests + Lint) | `./gradlew build` |

## Arbeitsmodell (schlank, ADR-0043)

**Taktgeber:** `docs/ROADMAP.md` von oben nach unten. Der Orchestrator (CLI-Session) arbeitet ohne Stopp durch und fragt Tom nur bei Blockern (fehlende Konten/Konsolen-Zugriffe) oder echten Produktentscheidungen.

**Rollen** (`.claude/agents/`; Subagents sehen die Konversation nicht — Auftrag muss vollständig sein):
- `builder` — baut ein **Paket** (ein oder mehrere zusammenhängende Roadmap-Punkte) inkl. Tests + knapper Doku auf eigenem Branch.
- `reviewer` — ein unabhängiger Review-Durchgang pro Code-PR.
- Kein separater Design-Schritt: UI folgt den bestehenden Compose-/Material-Mustern.

**Ablauf pro Paket:** Schneiden → `builder` → Orchestrator pusht + öffnet PR → `reviewer` → (max. **eine** Fix-Runde) → Squash-Merge → nächstes Paket.
- **Pakete statt Einzelpunkte:** zusammenhängende Roadmap-Punkte in einen PR bündeln, solange er reviewbar bleibt.
- **Merge-Schwelle:** nur **Critical** blockiert. Warnings werden in der Fix-Runde mitgenommen, wenn billig — sonst als Einzeiler ins BACKLOG. Suggestions ignorieren.
- **Ohne Review direkt mergen:** reine Doku-PRs, Agent-/Tooling-Konfig (`.claude/`, `.gitignore`) und triviale Fixes ohne Verhaltensänderung (Orchestrator darf diese selbst schreiben). Änderungen an Dependencies, Manifest, Security Rules oder Room-Schema immer mit Review.
- **Nach der Fix-Runde:** der `reviewer` prüft nur die Critical-Fixes nach; ist danach noch irgendein Critical offen → an Tom berichten (Circuit-Breaker).
- **Parallelität:** mehrere `builder` nur in eigenen Git-Worktrees mit dateidisjunktem Scope; Hotspots (`strings.xml`, Room-Schema/DB-Version) seriell; Konflikte in `docs/*` beim Rebase nach dem Merge auflösen.

**Doku-Minimum** (Struktur siehe `docs/README.md`):
- `docs/CHANGELOG.md`: **ein** kompakter Eintrag pro PR (2–5 Zeilen), keine ausführlichen Umsetzungsnotizen mehr.
- ADR nur bei echter Architektur-/Produktentscheidung, kurz (Kontext, Entscheidung, Konsequenzen; ~20 Zeilen).
- `docs/ROADMAP.md`: Punkte abhaken; `docs/BACKLOG.md`: Zurückgestelltes als Einzeiler.

## Produktprinzipien (immer einhalten)
- **Offline-Kern garantiert:** Der Kern (Spielen, Profile, Konfiguration, Statistik) setzt niemals Netzwerk, Cloud oder Konto voraus und ist werbe- sowie trackingfrei.
- **Online strikt opt-in:** Firebase-Online-Schicht (Login, Online-Multiplayer, Leaderboards, Freunde) ist optional — kein Zwangs-Login, kein Feature-Verlust ohne Konto (ADR-0023).
- **Werbung/Tracking nur im Online-Modus:** Der Offline-Kern ist frei von Werbung, Tracking und Telemetrie; Firebase-Nutzung ist rein funktional (kein Firebase Analytics/Crashlytics). Im opt-in-Online-Modus ist Werbung via Google AdMob inkl. üblichem Ad-Tracking bewusst zugelassen (ADR-0023).
- **Lokale Persistenz:** Daten (Spielstände, Profile, Einstellungen) bleiben auf dem Gerät. Room bleibt Source of Truth; Cloud-Daten sind opt-in-Ergänzung.
- **Konfigurierbarkeit:** Spielmodi/Regeln/Einstellungen sind anpassbar — Konfiguration ist ein Kernmerkmal, kein Nachgedanke.

## Git-Workflow
- Branch von aktuellem `main`: `feature/<thema>`, `fix/<thema>`, `docs/<thema>`. Nie direkt auf `main` committen.
- Conventional Commits (`feat:`, `fix:`, `test:`, `docs:`, `chore:`); wenige sinnvolle Commits reichen, gemergt wird per **Squash**.
- Push, PR und Merge macht nur der Orchestrator.
- Pre-existing Test-Failures gegen `main` verifizieren und nur melden.

## Konventionen
- Vor dem PR: `./gradlew test lint` grün (ein Aufruf).
- Tests für Happy Path + die relevanten Edge-Cases — gezielt, nicht erschöpfend.
- Kein Scope-Creep, keine Refactors nebenbei; bestehende Muster vor neuen.
