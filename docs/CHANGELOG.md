# TomsDarts — Changelog

> Chronologisches Änderungslog des Baus. Hier stehen (1) die **ausführlichen
> Umsetzungsnotizen** je erledigtem Roadmap-Punkt (früher die `→`-Prosa in der
> CHECKLISTE) und (2) das kompakte **Änderungslog**. Die Roadmap
> ([ROADMAP.md](ROADMAP.md)) selbst hält je Punkt nur einen Einzeiler + Link.
> Bewusste Entscheidungen liegen in den [ADRs](decisions/README.md).

---

## Ausführliche Umsetzungsnotizen

### Setup

**Android-Gerüst committen + nach `main` mergen** — Verifiziert: Gerüst liegt via
Commit `db1f618` („chore: scaffold Kotlin/Compose Android project") auf `main`
(Commit ist Vorfahr von `main`). Working Tree sauber, keine untracked Dateien.
Zentrale Gradle-/App-Dateien getrackt (`gradlew`, `gradlew.bat`,
`settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`,
`gradle/wrapper/gradle-wrapper.jar`, `gradle/libs.versions.toml`,
`app/src/main/AndroidManifest.xml`,
`app/src/main/java/com/mechanicel/tomsdarts/MainActivity.kt`). War bereits durch
frühere Commits erledigt — kein eigener Implementierungsschritt nötig, nur als
erledigt dokumentiert.

**Echte Gradle-Befehle in `CLAUDE.md` + Agents eintragen** — Verifiziert: Befehle
via Commit `f22cac7` eingetragen — vollständige `./gradlew`-Tabelle in `CLAUDE.md`
(`assembleDebug`, `installDebug`, `test`, `connectedAndroidTest`, `lint`, `build`)
und echte `./gradlew`-Befehle in `implementer`, `tester`, `fixer`, `reviewer`.
`designer` (read-only, plant nur) und `dokumentar` (git-basiert) brauchen keine
Gradle-Befehle. Keine Platzhalter mehr.

**Tech-Stack-Abschnitt in `CLAUDE.md` ergänzen** — Verifiziert: `CLAUDE.md` enthält
via Commit `f22cac7` den Abschnitt `## Tech-Stack` (Kotlin, Jetpack Compose,
Gradle Kotlin DSL, minSdk 26, `applicationId`). Der Hinweis „Tech-Stack noch nicht
eingerichtet / kein Scaffolding" existiert nirgends mehr in `CLAUDE.md`.

**Projekt-Checkliste ins Repo übernehmen** — Lag unter `docs/CHECKLISTE.md`; als
zentrale Steuerung in `CLAUDE.md` (Orchestrator-Loop) und im `dokumentar`-Agent
verankert. (Später abgelöst durch die Doku-Struktur-Aufteilung, siehe
[ADR-0016](decisions/0016-doku-struktur-aufteilung.md).)

### Phase 1 — Fundament

**Room einrichten (Dependencies, Database-Klasse, Schema-Export)** — Room `2.7.2`
(`room-runtime`, `room-ktx`, `room-compiler`) + KSP-Plugin `2.2.10-2.0.2` über den
Versionskatalog (`gradle/libs.versions.toml`) eingerichtet. Schema-Export aktiv
(`room.schemaLocation` → `app/schemas/...TomsDartsDatabase/1.json`, committet;
`app/schemas` als androidTest-Asset registriert). Minimale `@Database`-Klasse
`TomsDartsDatabase` (version 1, `exportSchema=true`) mit `Player` als Seed-Entity +
`PlayerDao`, damit die DB kompiliert/testbar ist. AGP-9-Workaround
`android.disallowKotlinSourceSets=false` in `gradle.properties` (AGP 9 hat
eingebautes Kotlin, KSP braucht das). Tests host-seitig unter Robolectric grün;
`test`, `lint`, `assembleDebug` alle BUILD SUCCESSFUL.

**Entities + DAOs: `Player`, `Match`, `Leg`, `Turn`, `Throw`** — `Player` +
`PlayerDao` waren bereits als Seed-Entity aus der Room-Einricht-Aufgabe vorhanden.
Neu ergänzt: Entities `Match` ("matches"), `Leg` ("legs"), `Turn` ("turns"),
`Throw` ("throws") sowie die Cross-Ref `MatchPlayer` ("match_players":
matchId/playerId/position) — letztere als bewusste Ergänzung, um die in der
Match-Config genannte „Spielerliste/Reihenfolge" relational sauber abzubilden.
Englische camelCase-Feldnamen konsistent zu `Player`. Je ein DAO im Stil von
`PlayerDao` (alle `suspend`): `MatchDao` (insert/getById/getAll/delete), `LegDao`
(insert/getById/getByMatch), `TurnDao` (insert/getById/getByLeg), `ThrowDao`
(insert/getById/getByTurn), `MatchPlayerDao` (insert/getById/getByMatch ORDER BY
position). Alle in `TomsDartsDatabase` eingebunden
(`@Database(entities=[Player, Match, Leg, Turn, MatchPlayer, Throw], version=1,
exportSchema=true)`); **version bleibt 1** (App unveröffentlicht, keine Migration),
Schema-JSON `app/schemas/.../1.json` neu erzeugt + committet. FK-/onDelete-Strategie:
CASCADE für die Hierarchie (Leg→Match, Turn→Leg, Throw→Turn, MatchPlayer→Match),
SET_NULL für `Match.winnerId`/`Leg.winnerId` (→Player), RESTRICT für `Turn.playerId`
und `MatchPlayer.playerId` (→Player, damit Spieler mit Spielhistorie nicht
versehentlich gelöscht werden). Indizes auf allen FK-Spalten. Tests host-seitig
(Robolectric, `./gradlew test`): Smoke-Test + 43 Edge-/Beziehungs-/FK-Constraint-
Tests, alle grün (CASCADE/SET_NULL/RESTRICT real verifiziert). `test`, `lint`,
`assembleDebug` BUILD SUCCESSFUL.

**Repository-Schicht über den DAOs** — `PlayerRepository` (`data/repository/`, ctor
`PlayerDao`): `observePlayers(): Flow<List<Player>>`, `getPlayer`, `addPlayer(name)`
(setzt `createdAt`), `updatePlayer`, `deletePlayer`. `MatchRepository`
(`data/repository/`, ctor MatchDao/LegDao/TurnDao/ThrowDao/MatchPlayerDao): dünne,
**regelfreie** Persistenz-Ops — `createMatch`, `addPlayerToMatch`, `addLeg`,
`addTurn`, `addThrow`; Reads `getMatches`/`getLegs`/`getTurns`/`getThrows`/
`getMatchPlayers`; `deleteMatch`. Keine Spielregeln/Score-Logik (kommt in Phase 2).
`PlayerDao` erweitert um `update`, `delete` und `observeAll(): Flow<List<Player>>`
(ORDER BY name) — Flow-basierte Beobachtung als reaktiver Standard für die spätere
UI. Manueller DI-Einstiegspunkt `AppContainer` (`data/AppContainer.kt`, ctor Context,
kein Hilt) baut DB-Singleton + `playerRepository`/`matchRepository` (`by lazy`).
DB-Singleton `TomsDartsDatabase.getInstance(context)` (thread-sicher, `@Volatile`
double-checked, file-basiert `tomsdarts.db`, `fallbackToDestructiveMigration()`).
Tests host-seitig (Robolectric, `./gradlew test`): PlayerRepository Smoke + 8
Edge-Cases, MatchRepository 9 (Reads/Isolation/CASCADE/Sortierung), AppContainer 1
Smoke — 18+ grün, kein Schema-Drift. `test`, `lint`, `assembleDebug` BUILD SUCCESSFUL.

**Profilverwaltung: Spieler anlegen / auflisten / bearbeiten / löschen (UI +
Persistenz)** — Erste Compose-UI der App: `ui/profile/ProfileScreen.kt` (stateful +
stateless `ProfileScreenContent`, TopAppBar „Spieler", ExtendedFAB „Neuer Spieler",
Loading/Empty/Content/Error-Rendering, Liste auf `widthIn(max=600.dp)` zentriert, 6
Previews), `ui/profile/PlayerListItem.kt` (Material3 `ListItem` + `HorizontalDivider`,
Avatar-Initiale, „Erstellt am dd.MM.yyyy", Overflow-`DropdownMenu` Bearbeiten/Löschen,
Zeilen-Tap → Bearbeiten), `ui/profile/ProfileDialogs.kt` (`PlayerEditDialog` für
Add+Edit mit Autofokus/Trim/Validierung, `DeletePlayerDialog` mit Bestätigung).
State/Logik: `ui/profile/ProfileUiState.kt` (sealed `ProfileUiState`
Loading/Empty/Content/Error, sealed `ProfileDialog` None/Add/Edit/ConfirmDelete) +
`ui/profile/ProfileViewModel.kt` (`uiState`/`dialog` als `StateFlow`, CRUD über
`PlayerRepository` mit Namens-Trim + Ablehnung leerer Namen, `retry()`, companion
`Factory`). App-Plumbing: `TomsDartsApp : Application` (hält `AppContainer`, im
Manifest als `android:name=".TomsDartsApp"`), neue Compose-Lifecycle-Deps
(`lifecycle-viewmodel-compose`, `lifecycle-runtime-compose` an lifecycle 2.6.1) +
`kotlinx-coroutines-test`. Alle UI-Strings in `res/values/strings.xml` (deutsch).
`MainActivity` zeigt jetzt `ProfileScreen` (Greeting entfernt). **Bewusst keine
Icon-Dependency** — Text-Glyphen/Avatar-Initiale. 19 ViewModel-Tests host-seitig
(Robolectric, `./gradlew test`) grün; Test-Flakiness über gemeinsame
`testing/MainDispatcherRule` deterministisch behoben. `test`, `lint`, `assembleDebug`
BUILD SUCCESSFUL, kein Schema-Drift. **Verifikation offen:** Compose-UI wurde nur
kompiliert + via Previews + ViewModel-Logik getestet, **nicht** auf echtem
Gerät/Emulator (keiner in der Bau-Umgebung) — siehe Roadmap-Zeile „Auf echtem Gerät
(S25) testen". **Damit ist Phase 1 — Fundament vollständig abgeschlossen.**

### Phase 2 — Kern-Gameplay

**Strategie-Interface für Spielmodi definieren** — Pures Domänen-Paket
`com.mechanicel.tomsdarts.game` (KEINE Android-/Room-/Compose-Abhängigkeit → reines
JUnit, ohne Robolectric). Generisches Strategie-Interface `GameMode<S : Any>` mit
modus-spezifischem Spielerzustand `S`: `key` (stabile, persistierbare Modus-Kennung,
z.B. "X01"), `displayName`, `initialState(config): S`,
`applyDart(state, dart, config): DartOutcome<S>`. Value-Objekte:
`Dart(segment, multiplier)` (`value = segment*multiplier`, `isDouble`/`isTriple`,
`isValid` mit Board-Regeln: segment∈{0,1..20,25}, mult∈1..3, Miss nur Single, Bull
nur Single/Double = kein Triple-Bull; Factories
`single/double/triple/bull/doubleBull/miss`), `GameConfig` (`startScore=501`,
`doubleOut=true`, `legsToWin=1`, `setsToWin=1` — pures Domänen-Konfig, entkoppelt von
der `Match`-Entity; Modus-Identität über `GameMode.key`, kein `modeType`-Feld in
`GameConfig`), `DartOutcome<S>` (`newState`, `bust`, `legWon`, `scored`). **Vertrag
(KDoc):** `applyDart` verarbeitet GENAU EINEN Dart; die Strategie ist zustandslos
bzgl. Aufnahme-Grenzen — das **Bust-Zurücksetzen** (Verwerfen der Aufnahme-Darts)
obliegt der aufrufenden Engine; `bust` und `legWon` nie gleichzeitig (`bust` XOR
`legWon`). Tests rein JUnit: `DartTest` (14) + `GameModeContractTest` (14, mit
Count-Up- und X01-Fake nur als Testcode) — 28 grün. `test`, `lint`, `assembleDebug`
BUILD SUCCESSFUL, kein Schema-Drift.

**X01-Modus (501, Double-Out) implementieren: Aufrechnen, Bust-Logik,
Checkout-/Double-Out-Prüfung, Leg-Sieg** — Erste konkrete `GameMode`-Strategie:
`X01Mode : GameMode<X01State>` (`key="X01"`, `displayName="X01"`) im puren
Domänen-Paket `com.mechanicel.tomsdarts.game`, `X01State(remaining: Int)` als
Spielerzustand. `initialState(config) = X01State(config.startScore)`. Regeln in
`applyDart`: `newRemaining = remaining - dart.value`; `< 0` → Bust. Mit Double-Out
(`config.doubleOut == true`): `== 0 && dart.isDouble` → Leg gewonnen (Doppel-Bull
zählt als Double); `== 0` ohne Double → Bust (Finish nur per Double); `== 1` → Bust
(Rest 1 nicht per Double ausspielbar); sonst regulär. Ohne Double-Out: `== 0` mit
beliebigem Wurf → Leg gewonnen. Bust gibt den **unveränderten Eingangszustand**
zurück (`scored = 0`); Engine verwirft ohnehin. Invariante **`bust` XOR `legWon`**
eingehalten. **startScore-agnostisch:** 301/501/701 unterscheiden sich nur über
`GameConfig.startScore` → **kein separater Modus** für 301/701 nötig (deckt die
Phase-3-„Startpunkte"-Auswahl mit ab). Tests rein JUnit: `X01ModeTest` (9) +
`X01ModeEdgeCasesTest` (22) = **31 grün** — Aufrechnen/Sequenzen, Checkout-Varianten
(D20/D1/Doppel-Bull/High-Checkout 170), Bust-Varianten, `doubleOut=false`, 301/701,
Invariante `bust` XOR `legWon`, Eingabe-Robustheit (dokumentiert IST-Verhalten, siehe
Backlog). `test`, `lint`, `assembleDebug` BUILD SUCCESSFUL, kein Schema-Drift.

**Eingabe-Screen (Ziffernblock) in Compose bauen** — Ziffernblock als eigenständige
Komponente umgesetzt — **noch nicht** an die Spiel-Logik/Persistenz gekoppelt (das
ist die nächste Roadmap-Zeile). Zwei Bausteine im neuen Paket
`com.mechanicel.tomsdarts.ui.input`: (1) **Pure Eingabe-Logik** (Compose-/Android-frei,
rein JUnit-testbar): `DartModifier{SINGLE,DOUBLE,TRIPLE}` (+ `multiplier`-Extension
1/2/3) und der immutable State-Holder `DartInputState(modifier, darts)` (max. 3 Darts)
mit Properties `isComplete`/`turnSum`/`canUndo`/`bullEnabled`/`inputEnabled` und puren
Transitionen `toggleDouble`/`toggleTriple` (exklusiv, erneut→SINGLE), `pressNumber(n)`
(nur 1..20, Auto-Reset auf SINGLE), `pressBull` (No-op bei TRIPLE; DOUBLE→Doppel-Bull/50,
sonst 25; Auto-Reset), `pressOut` (Miss/0 + Auto-Reset), `undo` (Modifier unverändert),
`startNewTurn`. Nach drei Darts sind alle Eingabe-Transitionen No-ops; nur
`undo`/`startNewTurn` bleiben wirksam. Pure Label-Funktionen (`DartLabel.kt`):
`dartShortLabel`/`numberKeyLabel`/`bullKeyLabel` (Präfixe `D-`/`T-`,
„Out"/„Bull"/„D-Bull"; bewusst nicht in strings.xml, da nicht-lokalisierte Glyphen).
(2) **Compose-UI** (`DartKeypad.kt`): stateless `DartKeypadContent` + stateful
`DartKeypad` (`rememberSaveable`-Saver → Aufnahme übersteht Rotation), Callback-Bündel
`DartKeypadCallbacks` (inkl. `onDart`/`onTurnComplete` als Kopplungspunkte für die
nächste Aufgabe). Layout: oben `TurnSlots` (3 Slot-Kacheln + Aufnahme-Summe), darunter
5×5-Raster (Zahlen 1–20 als 4-Spalten-Block links, Sondertasten rechts:
Undo/Out/Bull/Double/Triple); Live-`D-`/`T-`-Präfixe auf den Zifferntasten,
Double/Triple als `selected`-Toggle, bei voller Aufnahme nur Undo aktiv, Bull bei
TRIPLE deaktiviert. Responsive (Portrait/Landscape via `BoxWithConstraints`,
`widthIn(max≈600dp)`), A11y-contentDescriptions, Material3-Farbrollen, **keine**
Icon-Dependency. Neue Strings im Block „Eingabe (Ziffernblock)" in
`res/values/strings.xml`; 6 Previews. Tests rein JUnit: `DartInputStateTest` (49) +
`DartLabelTest` (14) = **63 grün** (keine Compose-Instrumentationstests — kein
Emulator). `test`, `lint`, `assembleDebug` BUILD SUCCESSFUL, kein Schema-Drift.

**Eingabe an die Spiel-Logik koppeln; throw-level speichern** — Vollständige Kopplung
**Ziffernblock → Spiel-Logik → Persistenz** für ein **Einzelspieler-X01-Leg** (Zwei
Spieler / Legs / Sets folgen in der nächsten Zeile). Drei Bausteine: (1) **Pure Engine**
`game.engine.LegEngine<S>` (modus-agnostisch, treibt `GameMode<S>`/`X01Mode` Dart für
Dart): Aufnahme-Verwaltung (max. 3 Darts), **Bust-Revert** (State zurück auf den
Aufnahme-Startzustand), **Sofort-Checkout**, `applyDart → DartResult`, `startNewTurn`,
`snapshot`, **`undoLastDart()`** (In-Turn-Undo; No-op bei leerer/beendeter Aufnahme).
+ `DartResult` / `LegEngineSnapshot`. (2) **`GameViewModel`** (`ui/game/`): repliziert
die gehoisteten `DartInputState`-Transitionen und treibt damit die Engine; legt bei
Init Match (`modeType="X01"`, `GameConfig(501, doubleOut=true, legsToWin=1,
setsToWin=1)`) + `MatchPlayer` + erstes Leg an; **persistiert throw-level**: pro
Aufnahme-Ende ein `Turn`(turnIndex, bust, totalScored) + dessen `Throw`s (alle
geworfenen Darts inkl. Bust-Darts); bei Checkout `endedAt`/`winnerId` auf Leg + Match.
`onUndo`, `onNewLeg` (neues Leg im selben Match), Factory `provideFactory(playerId)`.
Exponiert `uiState: StateFlow<GameUiState>` (Loading/Error/NoPlayer/Playing/Won) +
`bustEvents: StateFlow<Int>` (transientes Bust-Signal). (3) **UI**
`ui/game/GameScreen.kt` (stateful + stateless, 6 Previews): Scoreboard (Restpunkte
groß, liveRegion), eingebetteter `DartKeypadContent`, transientes **Bust-Banner**
(errorContainer, liveRegion=Assertive), **Won-Panel** („Geschafft!" + „Neues
Leg"/„Zurück"), Loading/Error/NoPlayer; Strings im Block „Spiel" in `strings.xml`,
Material3, keine Icon-Dependency. **Repository-Erweiterung:** `MatchDao`/`LegDao` um
`@Update` + `MatchRepository.updateMatch`/`updateLeg` ergänzt (reine DAO-Methoden,
**kein Schema-Drift**) — nötig, weil `@Insert(REPLACE)` über `ON DELETE CASCADE` die
schon persistierten Kinder gelöscht hätte. **Einstieg:** `MainActivity` als einfacher
State-Switch Profil ⇄ Spiel (kein navigation-compose, `rememberSaveable`); im Profil
startet **Tap auf den Spieler-Body** das Spiel (Edit/Delete nur noch im Overflow-Menü),
`ProfileScreen`/`PlayerListItem` um `onPlayClick`/`onPlay` erweitert. Tests rein
JVM/Robolectric: `LegEngineTest` + `LegEngineEdgeCasesTest` (inkl. undo) sowie **15
GameViewModel-Tests** (`GameViewModelTest` 6 + `GameViewModelEdgeCasesTest` 9;
Persistenz über `getTurns`/`getThrows` belegt: Turns/Throws/dartIndex, Bust-Turn,
Checkout→endedAt/winnerId, onUndo, onNewLeg, NoPlayer, Toggle) — alle grün,
deterministisch. `test`, `lint`, `assembleDebug` BUILD SUCCESSFUL, kein Schema-Drift.

**Zwei Spieler, Aufnahme-Wechsel, Legs/Sets** — Der Einzelspieler-Spielfluss ist auf
**Mehrspieler mit Aufnahme-Wechsel und Legs/Sets** erweitert, getragen von der neuen
puren Engine `game.engine.MatchEngine<S>` (modus-agnostisch, Android-/Room-/Compose-frei,
rein JUnit-testbar; in 3 Commits auf diesem Branch entstanden: pure Engine + Happy-Path
+ Edge-Cases). Sie kapselt über der `LegEngine` den **Werfer-Wechsel** nach jeder
Aufnahme, das **Leg-/Set-/Match-Ende** (`legsToWin`/`setsToWin`, „Best of X") und die
**Starter-Rotation** je Leg; Schnittstellen `applyDart → MatchDartResult`,
`startNewTurn`, `snapshot` (`MatchSnapshot`), `undoLastDart`. (1) **`GameViewModel`**
treibt jetzt `MatchEngine<X01State>` für `playerIds: List<Long>` (Factory
`provideFactory(playerIds)`) mit fester Konfig `GameConfig(startScore=501,
doubleOut=true, legsToWin=2, setsToWin=1)` → **Best of 3 Legs, 1 Set**. Init legt Match
(`modeType="X01"`) + **alle** `MatchPlayer` (position = Eingabe-Index) + erstes Leg an;
persistiert **pro Werfer-Aufnahme** `Turn`(playerId = Werfer)+`Throw`s (inkl.
Bust-Darts); schließt Leg via `updateLeg(winnerId/endedAt)` und Match via
`updateMatch(winnerId/endedAt)`; `onNewLeg` legt das (engine-intern bereits rotierte)
nächste Leg an. (2) **`GameUiState`** um `PlayerScoreUi(playerId, name, remaining,
legsWon, setsWon, isCurrent)` und die Zustände `Playing`(players, startScore, input,
currentLegNumber, currentSetNumber, legsToWin, setsToWin) / `LegWon`(players,
legWinnerName, nextStarterName, nextLegNumber, dartsUsed) / `MatchWon`(players,
matchWinnerName, dartsUsed) erweitert; `NoPlayer` = < 2 gültige Spieler. (3) **UI:**
neue Datei `ui/game/MatchScoreboard.kt` (`MatchScoreboard` + `PlayerScoreCard`,
Portrait-Row/Landscape-Kompaktzeile via `BoxWithConstraints`, aktiver Spieler per
`▸`-Glyph + `primaryContainer` hervorgehoben, `liveRegion=Polite`); `GameScreen` um
`LegWonContent`/`MatchWonContent` erweitert; `GameScreen`/`MainActivity` reichen
`playerIds: List<Long>` durch (`rememberSaveable` LongArray). (4) **Profil-Auswahlmodus:**
separater `ProfileSelectionState(active, selectedIds)`-StateFlow + VM-Methoden
`enterSelection`/`enterSelectionMenu`/`toggleSelect`/`exitSelection`/`startMatch`
(validiert ≥ 2); `ProfileScreen` mit CAB (✕ + „N ausgewählt") und FAB „Match starten
(N)" (disabled < 2); `PlayerListItem` zweiter Render-Pfad (Tap = toggle, Avatar =
Reihenfolge-Nr. auf `primary`, kein Overflow, `toggleable`/`role=Checkbox`); Tap im
Normalmodus startet den Auswahlmodus und selektiert die Zeile (wie Long-Press). Neue
deutsche Strings (Block „Spiel"/„Profil") in `res/values/strings.xml`.
**Schlüssel-Entscheidungen:** kein transientes Per-Aufnahme-Wechsel-Banner (nur
Hervorhebung + `liveRegion=Polite`); Auswahlmodus per Long-Press **und**
TopAppBar-Aktion „Match"; Auswahl-Indikator = Reihenfolge-Nummer im Avatar (kein
Checkbox); eigener String `game_next_leg`; `dartsUsed` (Mehrspieler) = Darts des
Gewinners im Gewinn-Leg (Bust-Darts des Gewinners zählen mit) — per Test als
IST-Verhalten dokumentiert, finale Statistik-Definition bleibt Produktentscheidung;
volle Spiel-Konfig (Startpunkte/Double-Out/Legs/Sets-Anzahl) kommt erst mit dem
Phase-3-Setup-Screen, bis dahin feste Best-of-3-Legs-Konfig. Siehe
[ADR-0015](decisions/0015-mehrspieler-match-legs-sets.md). Tests host-seitig
(Robolectric + In-Memory-Room + `MainDispatcherRule`): pure `MatchEngine` separat
gehärtet (`MatchEngineTest` + `MatchEngineEdgeCasesTest`), angepasste
`GameViewModelTest`/`GameViewModelEdgeCasesTest`, neue `GameViewModelHardeningTest`,
`ProfileViewModelSelectionTest`, `ProfileViewModelSelectionHardeningTest` — alle grün.
`test`, `lint`, `assembleDebug` BUILD SUCCESSFUL, **kein Schema-Drift** (Entities/DAOs
unverändert).

### Bugfixes / Robustheit

**Setup-Teilnehmer: Reorder-Button-Feedback stabilisieren (kosmetischer UI-Bug)** —
Beim Umsortieren (↑/↓) der Teilnehmer landete die Touch-Ripple / Highlight nach dem
Swap auf dem deaktivierten (ausgegrauten) Rand-Button. **Ursache:** Die Zeilen waren
per `key(playerId)` an die Spieler gebunden (spieler-stabile Identität); beim Swap
wanderte die Button-Identität mit an den Rand und behielt ihren Zustand (deaktiviert).

**Lösung:** `key()`-Wrapper entfernt → **positions-stabiles Rendering:** Die Zeilen
sind jetzt an ihren Listen-Slot gebunden, nicht am Spieler. Das Feedback des gedrückten
Buttons bleibt an seiner Bildschirmposition (erste/letzte Zeile: ↑/↓-Button jeweils
deaktiviert, nicht an den Spieler gekoppelt). Zusätzlich: **sofortiges Haptik-Feedback**
(`HapticFeedbackType.TextHandleMove`) direkt im `onClick` der drei Buttons (↑, ↓, ✕) —
liegt im Click-Handler, damit deaktivierte Buttons nicht vibrieren. Funktion unverändert
(Reihenfolge, Min-2, Rand-Verhalten), nur UX/Feedback. Keine neuen Tests nötig (keine
testbare Logik geändert), Suite grün. Siehe
[ADR-0019](decisions/0019-setup-teilnehmerverwaltung.md#konsequenzen-verfeinerung-rekompositions-strategie).

**Spieler mit Match-Historie löschbar machen (SET_NULL-Anonymisierung)** — Spieler konnten
bisher nicht gelöscht werden, wenn sie an einem Match teilnahmen (`MatchPlayer.playerId` +
`Turn.playerId` hatten `RESTRICT`-FK). Beim Löschen schlug die Operation still in der
Coroutine fehl (SQLiteConstraintException uncaught). **Produktentscheidung:** SET_NULL statt
CASCADE/RESTRICT — damit bleibt komplette Match-Historie erhalten (Darts, Turns, Legs,
Matches), der gelöschte Spieler wird anonymisiert (`playerId = NULL`). Fallback-String
`player_deleted` („Gelöschter Spieler") vorbereitet für künftige Statistik-/History-Screens.

**Umsetzung:** `Turn.playerId` und `MatchPlayer.playerId` auf nullable + `onDelete = SET_NULL`
umgestellt. **Erste echte Room-Migration:** `MIGRATION_1_2` geschrieben
(`data/Migrations.kt`; Tabellen `turns` und `match_players` mit `playerId NULLABLE`,
Indizes neu angelegt), `TomsDartsDatabase.version` auf 2 erhöht, beide Migrationen via
`.addMigrations` registriert. Schema v2 exportiert und committet (`app/schemas/.../2.json`).
**`fallbackToDestructiveMigration()` entfernt** — bislang Notfalllösung; Migration-Fehler
sollen nicht still als Datenverlust maskiert werden. **Bugfix:** `ProfileViewModel.deletePlayer`
mit `try/catch` (CancellationException rethrown), neuer Fehlerdialog `DeletePlayerErrorDialog`
(neuer State `ProfileDialog.DeleteError`), `profile_delete_message` angepasst („Match-
Historie wird anonymisiert"). **Test-Infrastruktur:** `room-testing` als `testImplementation`
ergänzt (war nur `androidTestImplementation`); MigrationTestHelper braucht Zugriff auf Schemas
— diese unter Robolectric via `debug` BuildType registriert (`mergeDebugAssets`). Bestehende
448+ Tests grün (new: `MigrationTest` mit `MigrationTestHelper` für v1→v2 Übergänge, leere +
befüllte DB, SET_NULL-Verhalten, FK-Uniqueness bleiben, Fehler-Dialog-Pfad, GameViewModel-
Regression-Schutz Match-Start mit gelöschter playerId). Siehe
[ADR-0020](decisions/0020-spieler-loeschen-set-null.md) für Entscheidungs-Detail und
[ADR-0008 Update](decisions/0008-datenmodell-entscheidungen.md) (RESTRICT-Strategie abgelöst).

### Phase 3 — Spiel-Setup-Screen: Startpunkt-Auswahl (301/501/701)

**Spiel-Setup-Screen mit Startpunkt-Karten eingebaut** — Der **Spiel-Setup-Screen**
(`ui/setup/SetupScreen.kt`, stateful + stateless `SetupScreenContent` + `SetupScreenCallbacks`
analog `GameScreen`-Muster) wird **zwischen Profil-Auswahl und Spiel** eingeschoben:
Profil → Setup → Spiel (neuer `SCREEN_SETUP`-State in `MainActivity`, gesteuert über
`rememberSaveable`). **Startpunkt-Auswahl** via auswählbare **Karten** (Row, `weight(1f)`,
Tap-Selektion) aus zentraler List `START_SCORES = listOf(301, 501, 701)`, Default 501
(`DEFAULT_START_SCORE`), persisted über `rememberSaveable`. Radio-Semantik für TalkBack
(`selectableGroup` + `selectable(role=RadioButton)`); `contentDescription` je Karte;
Touch-Target ≥ 48 dp. Full-Width-Button in der `bottomBar` („Match starten",
`setup_start_match` String); `BackHandler` → `onCancel` (zurück zur Profil-Auswahl).

**Flow-Änderung:** `GameScreen(playerIds, startScore, onExit)`, `GameViewModel.provideFactory`
erhält `startScore` + setzt es in die `GameConfig` (übrige Konfig weiterhin hartkodiert).
`MainActivity` reicht `startScore` via State-Flow durch. Persistenz: Der `startScore` läuft
automatisch bis in den `Match` (Domäne validiert nicht gegen `START_SCORES` — das ist
UI-only-Validierung).

**Strings:** Neue Block „Setup-Screen" in `res/values/strings.xml` (`setup_title`
„Spiel einrichten", `setup_start_score_label` „Startpunkte", `setup_start_match`
„Match starten", `setup_start_score_cd` Format-String „%d Startpunkte" für TalkBack);
`game_back` wiederverwendet.

**Tests:** Suite grün — **314 Tests**. Neue Tests: `GameViewModelStartScoreWiringTest`
(variiert nur `startScore`, Rest fix; dokumentiert IST-Verhalten: `startScore` außerhalb
der drei Karten läuft ungeprüft durch — Validierung lebt nur in der Setup-UI),
`SetupScreenConstantsTest` (`START_SCORES`/Default). Logik-Tests bestehende
`GameViewModelTest` (Wiring 301/501/701 via Factory) ergänzt.

**Bewusste Designentscheidungen (festgehalten in ADR-0018):** (1) Auswahl-Komponente
= **auswählbare Karten** statt Material-3 SegmentedButton — prominenter/größere Flächen
für die Bedienung am Board; (2) Primäraktion = **Full-Width-Button in der bottomBar**
(nicht FAB) — setup-typischer Bestätigungsschritt, scroll-fest; (3) Startpunkt-Labels
= **direkt aus zentraler Werteliste** gerendert (kein String je Zahl) + Format-String
für TalkBack; (4) Screen als erweiterbare **Section-Liste** aufgebaut (spätere Optionen
Double-Out/Legs-Sets/Spieleranzahl/Modus kommen als weitere Sections), ermöglicht atomare
Erweiterbarkeit. Dynamischer Spieltitel je Score bewusst **out of scope**.

Damit ist **Phase 3, atomarer Task 1** vollständig umgesetzt — Setup-Flow etabliert,
startScore-Durchreichung getestet, UI-only-Validierung dokumentiert.

**Spiel-Setup-Screen: Double-Out an/aus (Phase 3, Task 2)** — Der Setup-Screen wird um
eine zweite Konfigurationssektion erweitert: **Double-Out-Schalter** (Auschecken mit
Doppel an/aus). Neue `DoubleOutSection` unter der `StartScoreSection` mit Abschnitts-Label
„Auschecken", Titel „Double-Out", Erklärtext „Das letzte Feld muss ein Doppel sein.",
Material-3 `Switch`. **Toggle-Semantik:** Ganze Zeile toggelbar (`Modifier.toggleable`,
`Role.Switch`, ≥48dp), `Switch` mit `onCheckedChange=null` (semantische Toggle-Node,
nur eine für TalkBack). Konstante `DEFAULT_DOUBLE_OUT = true`. Der Wert läuft durch:
`SetupScreen` (`rememberSaveable`) → `onConfirm(playerIds, startScore, doubleOut)` →
`MainActivity` → `GameScreen(..., doubleOut)` → `GameViewModel.provideFactory(playerIds,
startScore, doubleOut)` → `GameConfig.doubleOut` → persistierter `Match.doubleOut`
(vorher hartkodiert `true`). Neue Strings im Block „Setup-Screen (Auschecken / Double-Out)"
in `res/values/strings.xml`. Previews: zwei neue (`Double-Out an` / `Double-Out aus`),
bestehende Previews aktualisiert. **Tests:** `GameViewModelDoubleOutWiringTest` (Wert-Durchreichung
für beide Werte bis in `Match`, Kombinationen mit `startScore` aus `START_SCORES`,
plus end-to-end fachlicher Effekt: `doubleOut=false` → Single-Checkout gewinnt das Leg;
`doubleOut=true` → dieselbe Dart-Folge = Bust). `SetupScreenConstantsTest` um
`DEFAULT_DOUBLE_OUT` erweitert. Suite grün — **324 Tests** gesamt; neu in diesem Task:
6 Wiring-Tests in `GameViewModelDoubleOutWiringTest` + 1 Konstanten-Test in
`SetupScreenConstantsTest`. **Bewusste Punkte:**
(1) Wortlaut „Auschecken" (Section-Label) vs. „Double-Out" (Titel) — etablierte Darts-
Begriffe; (2) Erklärtext für Laien; (3) `GameUiState.Playing` trägt bewusst kein
`doubleOut`-Feld — Observable nur über `Match`-Entity (architektonische Konsistenz,
da die Engine über das Match die Regeln konsultiert). Section-Pattern (erweiterbar wie
schon mit Startpunkte) bestätigt.

### Geräte-Test Phase 2 (S25)

**Auf echtem Gerät (Samsung S25) testen** — Verifiziert: Phase 2 (Kern-Gameplay) wurde
auf echtem Gerät (Samsung S25, Android 14) getestet. Spielerauswahl (Profil-Screen,
CAB + FAB „Match starten") und Punkt-/Dart-Eingabe (Ziffernblock) laufen stabil und
ohne Sichtungsprobleme. Drei Findings ermittelt:

1. **Letzte Aufnahme fehlende Anzeige (neues Feature):** `GameUiState.Playing` kennt
   nur die laufende Eingabe (`DartInputState.input`), aber keine Historie der zuletzt
   geworfenen Pfeile der letzten abgeschlossenen Aufnahme. Das erschwert es, schnell
   nachzuvollziehen, warum der aktuelle Rest übrig ist. Konkretes Beispiel: Rest 141,
   Werfer wirft T20/T20/20 → Rest 1 → Bust bei Double-Out. Ein Checkout-Vorschlag
   hätte gewarnt. Zwei separate, PR-große Arbeiten erforderlich: (a) Letzte Aufnahme
   im UI zeigen; (b) Checkout-Vorschlag generieren. **Einsortiert als Phase 3.5
   (X01-Feinschliff)**, zwei atomare Einträge in ROADMAP ergänzt.

2. **Rematch/Neues Match nach Match-Ende fehlt (bekanntes Backlog-Item):** Nach
   Match-Ende zeigt `MatchWonContent` nur „Zurück"-Aktion (onExit). Beim Wieder-
   Einstieg mit denselben Spielern wird das bereits beendete Match erneut geladen und
   sofort wieder „Match gewonnen" angezeigt statt einen Reset zu bieten. Bekannt vom
   Backlog (siehe [BACKLOG](BACKLOG.md)), eingeplant für Phase 3
   (Spiel-Setup-Screen, wo die Full-Konfig konfigurierbar wird). **Status: per
   Geräte-Test bestätigt.**

3. **Spieler mit Match-Historie nicht löschbar (bekannte ADR-Entscheidung):** Spieler,
   die an irgendeinem Match teilnahmen, können nicht gelöscht werden. `MatchPlayer.
   playerId` hat `onDelete = ForeignKey.RESTRICT` (Entscheidung ADR-0008). Beim Tap
   auf „Löschen" wird die Operation still in der Coroutine zurückgewiesen. Ist eine
   bewusste Designentscheidung (RESTRICT-Strategie statt CASCADE/SET_NULL), deren
   Produktkonsequenzen (Fehlermeldung für den Nutzer) erst klarer werden, wenn dieser
   Produktslot dran ist. **Status: per Geräte-Test bestätigt, Produktentscheidung
   ausstehend** (siehe [BACKLOG](BACKLOG.md) + [ADR-0008](decisions/0008-datenmodell-entscheidungen.md)).

Ableitung: Finding ① erzeugt zwei neue Roadmap-Einträge (Phase 3.5); Finding ② + ③
waren bereits erfasst und werden hiermit als geräte-getestet gekennzeichnet.

### Geräte-Test Phase 3 (S25)

**Auf echtem Gerät (Samsung S25) erneut testen** — Verifiziert: Phase 3 (Startpunkt- +
Double-Out-Auswahl im Setup-Screen) wurde auf echtem Gerät (Samsung S25, Android 14)
nachgetestet. Setup-Screen-Auswahl (Startpunkt 301/501/701 als Karten, Double-Out-Switch)
funktioniert stabil am Gerät. Zwei Punkte ergänzend nachgeprüft:

1. **Finding ② (Rematch/Neues Match nach Match-Ende):** Nach einem Match-Sieg zeigt die
   App die „Zurück"-Aktion an; Tap führt zurück zur Profil-Auswahl. Danach können Spieler
   erneut selektiert werden, und der neue Setup-Flow (Profil → Setup → frisches Match)
   lädt ein **neues, frisches Match** — nicht das beendete. **Damit funktioniert dieser
   Punkt faktisch** (Produktentscheidung CASCADE/SET_NULL/RESTRICT+Fehlermeldung noch offen).
   Backlog-Eintrag entsprechend als erledigt markiert.

2. **Finding ③ (Spieler mit Match-Historie nicht löschbar):** Spieler, die einmal in einem
   Match waren, lassen sich weiterhin **nicht löschen** — `RESTRICT`-FK schlägt still fehl.
   Produktentscheidung (CASCADE vs. SET_NULL vs. RESTRICT + Nutzerpflege) bleibt offen.
   **Einsortiert als atomare Bugfix-Aufgabe im neuen Abschnitt ‚Bugfixes / Robustheit'**
   in der Roadmap (RESTRICT-Strategie + Fehlermeldung oder Lösch-Strategie-Wechsel).

### Phase 4 — Around the Clock

**Around the Clock als zweiter Katalog-Modus** — Der gegner-unabhängige Sequenz-Modus
[ADR-0025](decisions/0025-around-the-clock-katalog-modus.md) wurde rein additiv
über die etablierte Modus-Infrastruktur (ADR-0022) umgesetzt.

**Regeln (Standard-Variante):** Ziele 1 → 2 → … → 20 der Reihe nach; aktuelles Ziel
mit beliebigem Multiplier treffen (Single/Double/Triple der Zielzahl zählen gleich) →
Ziel rückt um 1 vor. Jede andere Zahl, Bull und Miss sind No-Op. Leg-Sieg bei Treffer
der 20 (target > 20). Kein Bust, kein Checkout, gegner-unabhängig wie X01. `scored=1` pro Vorrücken.

**Neue/Geänderte Dateien:**
- Neu: `app/src/main/java/com/mechanicel/tomsdarts/game/AroundTheClockState.kt` (Value-Object, Konstanten `FIRST_TARGET=1`, `TOTAL=20`)
- Neu: `app/src/main/java/com/mechanicel/tomsdarts/game/AroundTheClockMode.kt` (`GameMode<AroundTheClockState>`, Regeln `applyDart`)
- Geändert: `app/src/main/java/com/mechanicel/tomsdarts/ui/game/ModeUiAdapter.kt` → neu `AroundTheClockUiAdapter` (board + checkout=null)
- Geändert: `app/src/main/java/com/mechanicel/tomsdarts/game/GameModeCatalog.kt` → 3. Eintrag `AROUND_THE_CLOCK` (usesStartScore=false, usesDoubleOut=false)
- Geändert: `app/src/main/java/com/mechanicel/tomsdarts/ui/game/GameViewModel.kt` → Factory-`AROUND_THE_CLOCK`-Zweig
- Geändert: `app/src/main/java/com/mechanicel/tomsdarts/ui/game/GameUiState.kt` → `PlayerBoardUi.AroundTheClock(target, completed)`
- Geändert: `app/src/main/java/com/mechanicel/tomsdarts/ui/game/MatchScoreboard.kt` → Board-Zweig `AroundTheClockBoard`, Hero-Zahl + „n / 20"-Fortschritt
- Geändert: `app/src/main/res/values/strings.xml` → 6 neue `game_atc_*`-Strings

**UI:** Ziel-Hero (aktuell anzusteuernde Zahl), Fortschritts-Label „n / 20" (n = completed),
defensive Verdrahtung für Post-Sieg-Zustand (target > 20 → Label bleibt „20 / 20"),
barrierefreie contentDescription (Ziel + Fortschritt), `NameLabel`/`LastTurnLine` wiederverwendet,
kein L/S auf der Karte.

**Tests:** 27 ATC-spezifische Tests grün:
- `AroundTheClockModeTest.kt` (11 Tests) — Happy Path (Vorrücken, Multiplier-Ignoranz, Sieg).
- `AroundTheClockModeEdgeCasesTest.kt` (12 Tests) — No-Op bei falscher Zahl/Bull/Miss, Solo, post-Sieg.
- `AroundTheClockMatchIntegrationTest.kt` (4 Tests) — LegEngine/MatchEngine-Verdrahtung.

**Gesamte Test-Suite:** 562 grün (bestehende 535 Tests unverändert + 27 neue ATC-Tests).

**Bewusst zurückgestellt (Backlog):** Bull-Finish-Variante (1 → 20 → Bull), Advance-by-Multiplier-Variante
(Double=+2/Triple=+3 Schritte). Siehe [ADR-0025 Backlog](decisions/0025-around-the-clock-katalog-modus.md#bewusst-zurückgestellt-backlog).

**Post-Sieg-Verhalten (beabsichtigt):** Nach target=21 (Sieg erkannt) werden weitere Würfe zu No-Ops —
es existiert kein Dart-Segment 21. Der UI-Adapter kappt `completed` defensiv auf den gültigen Bereich.

---

## Änderungslog (kompakt, chronologisch)

- _Erstanlage:_ Vision, Tech-Stack, Design-Entscheidungen (Eingabe + Delight),
  Setup-Status und Bau-Roadmap erfasst.
- _Workflow-Verankerung:_ `docs/CHECKLISTE.md` als zentrale Steuerung etabliert —
  Orchestrator-Loop in `CLAUDE.md` arbeitet die Liste top-down ab (genau eine
  Aufgabe pro Durchlauf, dann Stopp/„weiter"); `dokumentar`-Agent als Eigentümer
  der Datei festgelegt.
- _Setup-Aufgabe „Android-Gerüst committen/mergen" abgehakt:_ Verifiziert, dass
  das Gerüst via Commit `db1f618` bereits auf `main` liegt (Working Tree sauber,
  zentrale Gradle-/App-Dateien getrackt). Bereits durch frühere Commits erledigt,
  daher nur dokumentiert.
- _Setup-Aufgabe „Echte Gradle-Befehle eintragen" abgehakt:_ Verifiziert, dass die
  `./gradlew`-Befehle via Commit `f22cac7` in der `CLAUDE.md`-Tabelle und in den
  Agents `implementer`/`tester`/`fixer`/`reviewer` stehen; `designer`/`dokumentar`
  brauchen keine. Keine Platzhalter mehr — bereits durch früheren Commit erledigt,
  daher nur dokumentiert.
- _Setup-Aufgabe „Tech-Stack-Abschnitt in `CLAUDE.md`" abgehakt:_ Verifiziert, dass
  `CLAUDE.md` via Commit `f22cac7` den Abschnitt `## Tech-Stack` enthält und der
  Hinweis „Tech-Stack noch nicht eingerichtet / kein Scaffolding" entfernt ist.
  Bereits durch früheren Commit erledigt, daher nur dokumentiert. Damit sind **alle
  Setup-Aufgaben erledigt** — der Bau kann mit der Bau-Roadmap (Phase 1) fortfahren.
- _Phase 1 / „Room einrichten" abgehakt:_ Room `2.7.2` + KSP `2.2.10-2.0.2` über den
  Versionskatalog eingerichtet, Schema-Export aktiv (committetes Schema-JSON v1),
  minimale `@Database`-Klasse `TomsDartsDatabase`. `Player`-Entity + `PlayerDao`
  als Seed mit-implementiert, damit die DB kompiliert/testbar ist — die Roadmap-
  Zeile „Entities + DAOs" wurde entsprechend angepasst (`Player` erledigt, Rest
  offen). AGP-9-Workaround `android.disallowKotlinSourceSets=false` dokumentiert.
  Test-Strategie der Datenschicht als Design-Entscheidung festgehalten (Robolectric
  host-seitig, `@Config(sdk=[34])`, In-Memory-Room via `./gradlew test`, da kein
  Emulator). Backlog-Eintrag zu fehlenden `Player.name`-Constraints ergänzt.
  `test`, `lint`, `assembleDebug` grün.
- _Phase 1 / „Entities + DAOs" abgehakt:_ Entities `Match`, `Leg`, `Turn`, `Throw`
  + Cross-Ref `MatchPlayer` samt je einem DAO im `PlayerDao`-Stil ergänzt und in
  `TomsDartsDatabase` eingebunden (version bleibt 1, Schema-JSON v1 regeneriert +
  committet). FK-/onDelete-Strategie festgelegt und als Datenmodell-Entscheidung
  dokumentiert (CASCADE-Hierarchie, SET_NULL für winnerId, RESTRICT für playerId,
  Indizes auf allen FK-Spalten). Den Block „Vorgeschlagenes Datenmodell" auf
  „umgesetzt" umgestellt (englische camelCase-Feldnamen, `MatchPlayer` ergänzt) und
  neuen Abschnitt „Datenmodell-Entscheidungen" eingefügt (inkl. Schema-Versions-
  strategie: solange unveröffentlicht regenerieren statt migrieren). Zwei Backlog-
  Einträge aus den Tester-Hinweisen aufgenommen (`PlayerDao.delete` fehlt;
  keine CHECK-Constraints/Wert-Plausibilität auf DB-Ebene). 43+ Datenschicht-Tests
  grün; `test`, `lint`, `assembleDebug` BUILD SUCCESSFUL.
- _Phase 1 / „Repository-Schicht über den DAOs" abgehakt:_ `PlayerRepository` und
  `MatchRepository` (`data/repository/`) als dünne, regelfreie Wrapper über den DAOs
  ergänzt; `PlayerDao` um `update`/`delete`/`observeAll(): Flow` (ORDER BY name)
  erweitert; DB-Singleton `TomsDartsDatabase.getInstance` (thread-sicher,
  `fallbackToDestructiveMigration`) und manueller DI-Einstiegspunkt `AppContainer`
  (kein Hilt) hinzugefügt. Neuer Abschnitt „Repository-/DI-Schicht" unter
  Design-Entscheidungen (manuelles DI, DB-Singleton, regelfreie Repositories,
  Flow-Lesen). Backlog-Item „`PlayerDao` hat kein `delete()`" als erledigt markiert;
  zwei neue Backlog-Hinweise aufgenommen (`fallbackToDestructiveMigration` no-arg
  deprecated; `AppContainer`/DB-Singleton unter Robolectric eingeschränkt testbar).
  18+ Repository-/Container-Tests grün; `test`, `lint`, `assembleDebug` BUILD SUCCESSFUL.
- _Phase 1 / „Profilverwaltung" abgehakt — Phase 1 (Fundament) damit vollständig
  abgeschlossen:_ Erste Compose-UI der App umgesetzt (`ui/profile/`: `ProfileScreen`,
  `PlayerListItem`, `ProfileDialogs`, `ProfileUiState`, `ProfileViewModel`) mit voller
  Spieler-CRUD über `PlayerRepository` (anlegen/auflisten/bearbeiten/löschen). App-Plumbing
  `TomsDartsApp : Application` (hält `AppContainer`, im Manifest registriert), `MainActivity`
  zeigt jetzt `ProfileScreen` statt Greeting. Neuen Abschnitt „UI-/ViewModel-Schicht" unter
  Design-Entscheidungen ergänzt (manuelles DI bis in die UI via Application/`Factory`;
  sealed `ProfileUiState`/`ProfileDialog` + `StateFlow` + `collectAsStateWithLifecycle`;
  Stateless/Stateful-Trennung; bewusst keine Icon-Dependency; `ListItem`+`HorizontalDivider`;
  ViewModel-Test-Muster mit gekoppeltem Test-Scheduler `MainDispatcherRule`). Drei
  Backlog-Einträge aufgenommen (Undo-Snackbar nach Löschen [D]; Hinweis bei doppeltem Namen
  [E]; Profil-UI auf echtem Gerät / Compose-Instrumentationstests, da kein Emulator).
  19 ViewModel-Tests grün; `test`, `lint`, `assembleDebug` BUILD SUCCESSFUL, kein
  Schema-Drift. Verifikation der UI auf echtem Gerät (S25) bleibt offen (Backlog/Phase 2).
- _Phase 2 / „Strategie-Interface für Spielmodi definieren" abgehakt:_ Pures
  Domänen-Paket `com.mechanicel.tomsdarts.game` ohne Android-/Room-/Compose-Bezug
  angelegt: generisches Strategie-Interface `GameMode<S : Any>` (`key`, `displayName`,
  `initialState`, `applyDart`) + Value-Objekte `Dart`, `GameConfig`, `DartOutcome<S>`.
  Vertrag dokumentiert: `applyDart` verarbeitet genau einen Dart, Bust-Revert obliegt
  der Engine, `bust` XOR `legWon`. Neuen Abschnitt „Spielmodi-Domänenlogik" unter
  Design-Entscheidungen ergänzt (generisches `GameMode<S>`; pure Domäne entkoppelt von
  Room/UI; Bust-Revert in der Engine; Modus-Identität über `key`; `GameConfig`+`key`↔
  `Match`-Mapping in späterer Engine; bewusste Nicht-Aufnahme modusspezifischer
  Konfigfelder / YAGNI). Bestehende „Spielmodi"-Design-Entscheidung („gemeinsames
  Strategie-Interface") als jetzt umgesetzt markiert; im Tech-Stack die Zeile
  „austauschbare Strategie" entsprechend annotiert. Backlog-Eintrag „Engine-/
  Mapping-Schicht" als Orientierung für die X01-/Engine-Aufgaben aufgenommen.
  28 reine JUnit-Tests grün (`DartTest` 14, `GameModeContractTest` 14); `test`,
  `lint`, `assembleDebug` BUILD SUCCESSFUL, kein Schema-Drift.
- _Phase 2 / „X01-Modus (501, Double-Out) implementieren" abgehakt:_ Erste konkrete
  `GameMode`-Strategie `X01Mode : GameMode<X01State>` (`key="X01"`) + Zustands-Typ
  `X01State(remaining)` im puren Domänen-Paket `com.mechanicel.tomsdarts.game`.
  `applyDart`-Regeln: Aufrechnen (`remaining - dart.value`), Bust bei `< 0`; mit
  Double-Out Finish nur per Double (`== 0 && isDouble`, Doppel-Bull eingeschlossen),
  `== 0` ohne Double und `== 1` → Bust; ohne Double-Out gewinnt `== 0` mit beliebigem
  Wurf. Bust liefert unveränderten Eingangszustand (`scored = 0`), Invariante
  `bust` XOR `legWon`. **startScore-agnostisch** → 301/501/701 = ein Modus,
  verschiedene `GameConfig.startScore`. Design-Entscheidungen ergänzt (X01 als erste
  Strategie, startScore-agnostisch, `X01Mode` ohne Eingabe-Guards) und die
  „Spielmodi"-Entscheidung annotiert (Kern-Modus umgesetzt; 301/701 durch
  startScore-agnostischen `X01Mode` abgedeckt). Backlog-Eintrag „Engine validiert
  Darts/Config" mit den drei dokumentierten Robustheits-Lücken aufgenommen. 31 reine
  JUnit-Tests grün (`X01ModeTest` 9, `X01ModeEdgeCasesTest` 22); `test`, `lint`,
  `assembleDebug` BUILD SUCCESSFUL, kein Schema-Drift.
- _Phase 2 / „Eingabe-Screen (Ziffernblock) in Compose bauen" abgehakt:_ Ziffernblock
  als eigenständige Komponente im neuen Paket `com.mechanicel.tomsdarts.ui.input`
  umgesetzt — pure, Compose-/Android-freie Eingabe-Logik (`DartInputState` +
  `DartModifier` + Label-Funktionen, rein JUnit-testbar) getrennt von der Compose-UI
  (`DartKeypad`, stateless/stateful, `rememberSaveable`-Saver). 5×5-Layout (Zahlen
  1–20 + Sondertasten Undo/Out/Bull/Double/Triple), D-/T-Modifikator mit Auto-Reset,
  3 Slots + Aufnahme-Summe, Bull bei TRIPLE gesperrt, responsiv, keine Icon-Dependency.
  Unterabschnitt „Umsetzung" zur Design-Entscheidung „Eingabe (Ziffernblock)" ergänzt
  (Logik/UI-Trennung, Rotationsfestigkeit, bewusste Sperr-statt-Auto-Clear-Semantik
  via `startNewTurn()` durch den Aufrufer, angezeigte Aufnahme-Summe, Bull-Semantik).
  Zwei Backlog-Einträge aufgenommen (`PluralsCandidate`-Lint-Warnungen für „%d Punkte"-
  contentDescriptions; Ziffernblock-UI nicht on-device/instrumented verifiziert).
  **Bewusst NICHT** an Spiel-Logik/Persistenz gekoppelt — das ist die nächste Roadmap-
  Zeile „Eingabe an die Spiel-Logik koppeln; throw-level speichern". 63 reine JUnit-Tests
  grün (`DartInputStateTest` 49, `DartLabelTest` 14); `test`, `lint`, `assembleDebug`
  BUILD SUCCESSFUL, kein Schema-Drift.
- _Phase 2 / „Eingabe an die Spiel-Logik koppeln; throw-level speichern" abgehakt:_
  Vollständige Kopplung Ziffernblock → Spiel-Logik → Persistenz für ein
  **Einzelspieler-X01-Leg**. Neu: pure `game.engine.LegEngine<S>` (Aufnahme-Bündelung,
  Bust-Revert, Sofort-Checkout, `undoLastDart`, `snapshot`; + `DartResult`/
  `LegEngineSnapshot`), `GameViewModel` (`ui/game/`: koppelt `DartInputState` an die
  Engine, persistiert pro Aufnahme `Turn`+`Throw`s inkl. Bust-Darts, setzt bei Checkout
  `endedAt`/`winnerId`, `onUndo`/`onNewLeg`, `provideFactory`), `GameUiState`
  (Loading/Error/NoPlayer/Playing/Won) + transientes `bustEvents`, und `GameScreen`
  (Scoreboard, eingebetteter Keypad, Bust-Banner, Won-Panel, 6 Previews; Strings im
  Block „Spiel"). `MatchDao`/`LegDao` um `@Update` + `MatchRepository.updateMatch`/
  `updateLeg` ergänzt (CASCADE-Schutz statt REPLACE-Insert; kein Schema-Drift).
  Einstieg: `MainActivity` als State-Switch Profil ⇄ Spiel (kein navigation-compose);
  Profil-Tap auf den Spieler-Body startet das Spiel (Edit/Delete in den Overflow).
  Neuen Abschnitt „Spiel-Engine & Eingabe-Kopplung" unter Design-Entscheidungen ergänzt
  (Engine-getriebene Kopplung, throw-level pro Aufnahme inkl. Bust-Darts, `@Update` statt
  REPLACE, sealed `GameUiState`+`bustEvents`, State-Switch-Navigation, Profil-Tap-Einstieg,
  `Match.modeType="X01"`). Fünf Backlog-Einträge aufgenommen (dartsUsed-Semantik,
  fehlender Error-Retry-Hook, `onNewLeg` bei `legsToWin=1`, `Throw.dartIndex`-KDoc
  1..3 vs. 0..2, Game-Screen nicht on-device verifiziert). Tests rein JVM/Robolectric:
  `LegEngineTest`/`LegEngineEdgeCasesTest` + 15 GameViewModel-Tests grün; `test`, `lint`,
  `assembleDebug` BUILD SUCCESSFUL, kein Schema-Drift.
- _Phase 2 / „Zwei Spieler, Aufnahme-Wechsel, Legs/Sets" abgehakt:_ Mehrspieler-Match
  mit Aufnahme-Wechsel und Legs/Sets über die neue pure `MatchEngine<S>` umgesetzt
  (Werfer-Wechsel, Leg-/Set-/Match-Ende via `legsToWin`/`setsToWin`, Starter-Rotation);
  `GameViewModel` treibt `MatchEngine<X01State>` für `playerIds` (feste Konfig Best of 3
  Legs, 1 Set), Mehrspieler-Persistenz (`MatchPlayer` + Legs, throw-level pro
  Werfer-Aufnahme); `GameUiState` um `PlayerScoreUi`/`Playing`/`LegWon`/`MatchWon`
  erweitert; neue UI `MatchScoreboard`/`PlayerScoreCard`; Profil-Auswahlmodus als
  Spiel-Einstieg (CAB + FAB, ≥ 2 Spieler). Design-Entscheidung „Mehrspieler-Match /
  Legs/Sets" ergänzt. Alle Tests grün; `test`, `lint`, `assembleDebug` BUILD SUCCESSFUL,
  kein Schema-Drift.
- _Geräte-Test Phase 2 (S25) — Findings erfasst:_ App wurde auf echtem Gerät
  (Samsung S25) getestet. Spielerauswahl + Punkt-Eingabe sauber. Drei Findings:
  (1) Letzte Aufnahme/Checkout-Vorschlag fehlende UI-Ergänzungen → zwei neue
  Roadmap-Einträge Phase 3.5 (atomare PR-Größe je) hinzugefügt. (2) Rematch nach
  Match-Ende fehlt → bekanntes Backlog-Item, Status auf „geräte-getestet" gesetzt.
  (3) Spieler mit Match-Historie nicht löschbar (RESTRICT) → bekannte ADR-0008-
  Entscheidung, Status auf „geräte-getestet" gesetzt, Produktentscheidung ausstehend.
- _Doku-Struktur-Aufteilung:_ `docs/CHECKLISTE.md` (~957 Zeilen) nach Belang aufgeteilt:
  atomare [ROADMAP.md](ROADMAP.md), [BACKLOG.md](BACKLOG.md), dieses CHANGELOG und
  ein ADR je Design-Entscheidung unter [decisions/](decisions/README.md). CHECKLISTE
  wird zum Pointer-Stub. Roadmap-Punkte rückwirkend atomisiert; ausführliche
  Umsetzungsnotizen hierher verschoben. `CLAUDE.md` + `dokumentar`-Agent auf
  `docs/ROADMAP.md` als Taktgeber umgestellt. Kehrt den „CHECKLISTE-only"-Ansatz aus
  Commit `a19ee18` bewusst um — siehe
  [ADR-0016](decisions/0016-doku-struktur-aufteilung.md).
- _Phase 3 / „Spiel-Setup-Screen: Startpunkt-Auswahl (301/501/701)" abgehakt:_
  Spiel-Setup-Screen (`SetupScreen`, auswählbare Karten) eingeschoben zwischen
  Profil-Auswahl und Spiel (neuer `SCREEN_SETUP`-State). Startpunkt-Auswahl via
  zentrale List (301/501/701, Default 501); startScore läuft durchgängig in
  GameConfig + Match; UI-only-Validierung (Domäne validiert nicht); Screen als
  erweiterbare Section-Liste aufgebaut (spätere Optionen als neue Sections);
  Full-Width-Button in bottomBar, Radio-Semantik für TalkBack. 314 Tests grün,
  neue Wiring-Tests für startScore-Variationen. Designentscheidungen in
  [ADR-0018](decisions/0018-setup-screen-startpunkt.md) festgehalten. Test-Lücken
  (Setup-UI only @Preview, kein Gerät) ins BACKLOG eingefügt.
- _Phase 3 / „Spiel-Setup-Screen: Double-Out an/aus" abgehakt:_ Setup-Screen um
  `DoubleOutSection` (Switch-Toggle: an/aus) erweitert; Abschnitts-Label „Auschecken",
  Titel „Double-Out", Erklärtext für Laien; ganze Zeile toggelbar (`Role.Switch`,
  ≥48dp); Wert läuft durch `SetupScreen` → `MainActivity` → `GameScreen` →
  `GameViewModel.provideFactory` → `GameConfig` → `Match.doubleOut`. Default `true`.
  Neue Strings + zwei Previews (an/aus); bestehende Previews aktualisiert. 324 Tests
  grün (`GameViewModelDoubleOutWiringTest` + Konstanten-Test): Wert-Durchreichung für
  beide Werte, Kombinationen mit `START_SCORES`, plus fachlicher Effekt (Single-Checkout
  vs. Bust nach Regel). Bewusste Design: Section-Pattern bestätigt; `GameUiState.Playing`
  trägt kein `doubleOut` (Observable über `Match`). Siehe [CHANGELOG](CHANGELOG.md#spiel-setup-screen-double-out-anaus-phase-3-task-2) (ausführlich).
- _Phase 3 / „Spiel-Setup-Screen: Anzahl Legs/Sets („Best of X")" abgehakt:_ Setup-Screen um zwei neue Sections erweitert: **`BestOfSection` für Legs + Sets** (je Auswahl aus 1/3/5, nur ungerade). Generische Komponenten `BestOfSection`/`BestOfCard` (an `StartScoreSection`/`StartScoreCard` gespiegelt). **Architektur-Kern:** Einzige Umrechnungsstelle `bestOfToWin(bestOf: Int): Int = (bestOf + 1) / 2` — UI spricht „Best of X", Domäne bleibt „first to N" (`GameConfig.legsToWin`/`setsToWin`, `MatchEngine`). Defaults `DEFAULT_LEGS_BEST_OF=3` (→ legsToWin=2) und `DEFAULT_SETS_BEST_OF=1` (→ setsToWin=1) erhalten bisherige Hartcodierung. Durchreichung über `SetupScreen` → `MainActivity` → `GameScreen` → `GameViewModel.provideFactory` → `GameConfig` + `Match` (persistiert). Neue Strings (Block „Spiel-Setup (Anzahl Legs/Sets)") mit Plurals für Accessibility. Tests: `GameViewModelLegsSetsWiringTest` (alle Leg/Set-Kombinationen + Regressionsschutz) + `SetupScreenConstantsTest`-Erweiterung (Invarianten). 343 Tests grün (gesamt, +12 neu). Entscheidungen in [ADR-0018 Erweiterung](decisions/0018-setup-screen-startpunkt.md#anwendung-phase-3--task-3-legssetsauswahl) festgehalten.
- _Geräte-Test Phase 3 (S25) — Setup-Auswahl + Findings-Update:_ Phase 3
  (Setup-Screen-Auswahl) auf echtem Gerät (S25) nachgetestet; Startpunkt- und
  Double-Out-Auswahl funktionieren stabil. Zwei Findings aktualisiert: (1) Finding ②
  (Rematch nach Match-Ende) funktioniert faktisch über den neuen Setup-Flow
  (Profil → Setup → frisches Match) — im BACKLOG als erledigt markiert. (2) Finding ③
  (Spieler mit Match-Historie nicht löschbar / RESTRICT-FK) bestätigt, neu als
  atomare Bugfix-Aufgabe im Abschnitt „Bugfixes / Robustheit" in der ROADMAP
  aufgenommen (Produktentscheidung Lösch-Strategie noch offen).
- _Phase 3 / „Spiel-Setup-Screen: Spieleranzahl (Teilnehmerverwaltung)" umgesetzt:_
  Neue **Teilnehmer-Section** als erste Section im Spiel-Setup-Screen eingefügt: zeigt
  die im Profil-Auswahlmodus gewählten Spieler (geordnete Liste mit Positions-Avatar +
  Name) und macht sie im Setup bearbeitbar — **Reihenfolge ändern** (↑/↓-Buttons für
  Nachbar-Swap) und **einzelne Spieler entfernen** (✕-Buttons). Reihenfolge ist fachlich
  relevant (Starter-Rotation der `MatchEngine`). **Untergrenze 2 Teilnehmer** (`MIN_MATCH_PLAYERS`):
  durchgesetzt auf Reducer-Ebene (`removePlayerAt` ist No-op bei size ≤ 2), ✕-Buttons
  deaktiviert bei genau 2 mit sichtbarem min-Hinweis, und der „Match starten"-Button
  ist an `participants.size >= MIN_MATCH_PLAYERS` gekoppelt (Verteidigungslinie auf
  Setup-Ebene). **Architektur:** neue Datei `ui/setup/SetupParticipants.kt` (Modell `data
  class SetupPlayer`, geteilte Konstante `MIN_MATCH_PLAYERS = 2`, reine Reducer-Funktionen
  `movePlayerUp`/`movePlayerDown`/`removePlayerAt` host-testbar ohne Android-/Compose-Laufzeit);
  neues `ui/setup/SetupViewModel.kt` (Namensauflösung der `playerIds` zu `SetupPlayer`
  über `PlayerRepository`, geordnete Liste als `StateFlow`, `provideFactory`-DI analog
  `GameViewModel`). `SetupScreen` rendert neue `ParticipantsSection`/`PlayerReorderRow`/
  `PositionAvatar`. `ProfileScreen` nutzt jetzt die **geteilte** `MIN_MATCH_PLAYERS`
  (vorher separate private const). `MainActivity` reicht die im Setup editierte, geordnete
  ID-Liste durch. **Neue Dependency:** `androidx.compose.material:icons-core` (AndroidX,
  via Material-BOM) für ↑/↓/✕-Icons — offline, kein Netzwerk/Tracking. In
  `app/build.gradle.kts` + `gradle/libs.versions.toml`. Neue Strings/Plurals im Block
  „Setup-Screen (Teilnehmerverwaltung)" in `res/values/strings.xml`. **Tests:** grün —
  neu hinzugekommen 2 Testdateien (`SetupParticipantsTest` 220 Tests für Reducer-Logik,
  `SetupViewModelTest` 215 Tests für ViewModel-Namensauflösung und State-Management). 
  Gesamt 378 Tests, konsistent mit vorigen Messungen plus neuer Tests. Siehe
  [ADR-0019](decisions/0019-setup-teilnehmerverwaltung.md) für Architektur-Entscheidungen
  (Nachbar-Swap statt Drag-Reorder, Min-2-Schutz auf mehreren Ebenen, ViewModel-Pattern
  mit Namensauflösung, geteilte Konstante, neue `material-icons-core`-Dependency).
- _Doku — Firebase-/Online-Vorhaben (Phase 7):_ ADR-0023 (Firebase als optionale Online-Schicht, opt-in Login/Online-Multiplayer/Leaderboards/Freunde, AdMob-Werbung nur im Online-Modus), FIREBASE.md (Konzept-Doku mit Details zu Features, Produktzuordnung, Werbung, Datenschutz, offene Fragen), Roadmap Phase 7 ergänzt (15 atomare Tasks), CLAUDE.md-Prinzipien präzisiert (Offline-Kern garantiert werbe-/trackingfrei, Online strikt opt-in, AdMob/Ad-Tracking nur online), ADRs 0001/0015/0017 mit Update-Hinweisen versehen; Auftakt zum bewussten Verschieben des absoluten Tracking-Verbots auf den Online-Modus.

### Phase 3.5 — X01-Feinschliff

**Letzte Aufnahme (Darts des letzten Zugs) pro Spieler auf der Scoreboard-Karte anzeigen** — Aus dem
Geräte-Test Phase 2 (Samsung S25) kam das Feedback: Nutzer können nicht schnell
nachvollziehen, welche Darts gerade gezählt wurden (z.B. „Rest 141, Werfer wirft
T20/T20/20 → Rest 1 → Bust"). Lösung: **jede Spieler-Karte im Scoreboard** zeigt jetzt
die **zuletzt abgeschlossene Aufnahme ihres Spielers** (pro-Spieler-Isolation, nicht global).
**State:** `PlayerScoreUi` um zwei Felder erweitert: `lastTurnDarts: List<Dart>` (bis zu 3 Darts)
und `lastTurnBust: Boolean` (beide per Spieler). **Keine globalen Felder** in `GameUiState.Playing`.
**`GameViewModel`** hält intern die Map `lastTurnByPlayer: MutableMap<Long, LastTurn>` mit interner
`data class LastTurn(darts: List<Dart>, bust: Boolean)` (pro Werfer-playerId), setzt beim 
Aufnahme-Ende aus `result.legSnapshot.turnDarts`/`result.bust`, reset beim Leg-Start via `onNewLeg()`. **UI:** neue private Composable `LastTurnLine` auf jeder
`PlayerScoreCard` (compact + non-compact Zweig); Darstellung: `dartShortLabel()` (z.B. "T-20")
mit " · " verbunden, Zugsumme in Klammern; bei Bust: Text färbt sich in `error`-Farbe und zeigt
„(Bust)" statt Summe (nur der Text, nicht die Kartenbg). Leerer Zustand: dezenter Platzhalter „–"
für stabile Kartenhöhe. **Barrierefreiheit:** neue Helferfunktion `dartSpokenLabel(dart)` (Teil
von `DartLabel.kt`) erzeugt ausgeschriebene Screenreader-Labels („Double 20", „Triple 20",
„Doppel-Bull", „Daneben"); `contentDescription` der Karte wird um die letzte Aufnahme erweitert
(kein separates `LiveRegionMode.Polite` wie bei der globalen Bar — a11y-Info nur über die
Karten-Semantik). Neue Strings im Block „Letzte Aufnahme (pro Spieler)" in `res/values/strings.xml`:
`game_last_turn_value` (Format „Dart-Text (Summe)" für normale Aufnahmen), `game_last_turn_bust`
(Text „Bust"), `game_last_turn_empty` (Platzhalter „–"), plus `game_player_last_turn_cd` und
`game_player_last_turn_cd_bust` als contentDescription-Format-Strings für TalkBack.
**Tests:** 401 grün (neu: `GameViewModelLastTurnHardeningTest` mit 6 Tests für Isolation, Bust,
Undo, Mehrspieler, frühes Checkout, Reset; erweiterte `GameViewModelTest` + `DartLabelTest`
mit `dartSpokenLabel`-Coverage). `test`, `lint`, `assembleDebug` BUILD SUCCESSFUL, kein Schema-Drift.
**Bewusste Design-Entscheidung (dokumentiert):** Pro-Spieler-Isolation statt globale Bar:
Jede Karte ist zuständig für ihren Spieler; `legWon`/`matchWon`-Snapshots rendern `lastTurnDarts`
aktuell nicht (YAGNI), daher stale-Zustand-Doku in Tests statt UI-Bug.

**Checkout-Vorschlag für Rest ≤ 170 (Double-Out) im Spiel-Screen anzeigen** — Hilfestellung beim
Auschecken (Phase 3.5, zweiter Task). Der Checkout-Vorschlag wird als **dezente Geist-Hinweise in den
freien Wurf-Slots** (anstelle einer separaten Zeile zwischen Scoreboard und Keypad) angezeigt.
**Beispiel:** Rest 170 → Werfer sieht in den drei Slot-Kacheln: „T-20" (kursiv, grau) / „T-20" (kursiv, grau) /
„D-Bull" (kursiv, grau); ein getippter Wurf ersetzt seinen Geist. **Scope:** nur für den aktuellen Werfer,
nur bei `doubleOut=true`, nur für checkbare Reste 2–170 (Rest 1, Bogey-Reste 159/162/163/165/166/168/169
und Reste < 2 oder > 170 zeigen keinen Vorschlag). Die Anzeige **aktualisiert sich live** pro akzeptiertem Dart
(Rest sinkt → neuer Vorschlag).

**Bugfix — darts-left-Fit-Regel:** Der Checkout-Vorschlag erscheint nur, wenn er **komplett in die verbleibenden
freien Slots passt** (`checkout.size <= freeSlots`). Beispiel: Bei 2 geworfenen Darts (1 freier Slot) wird ein
2-Dart-Checkout (z. B. für Rest 40) nicht gezeigt — vorher hätte er fälschlicherweise angezeigt werden können
und war unerreichbar. Das ist der Kernpunkt des Bugfixes.

**Architektur — generierte, korrektheits-garantierte Tabelle:** Neue pure Domänenfunktion
`game/Checkout.kt` `checkoutSuggestion(remaining: Int, doubleOut: Boolean): List<Dart>?` erzeugt
die Vorschlagstabelle **einmalig beim Init** aus allen physikalisch möglichen 1–3-Dart-Kombinationen
(`buildCheckoutTable`) und cacht sie (`CHECKOUT_TABLE`). Kein manuales Lookup-Verzeichnis — statt
dessen wird jeder Eintrag deterministisch berechnet: Das Ergebnis summiert exakt auf den Rest und
endet garantiert auf einem Doppel. **Konsequenz:** Korrektheit ist konstruktionsbedingt, nicht
testabhängig (jeder Route-Eintrag ist per Aufbau korrekt). Bei mehreren gültigen Routen gleicher
Dart-Länge wird die konventionellste gewählt (Komfort-Comparator: bevorzugte Finish-Doppel wie D-20
vor kleineren, bevorzugte Setup-Darts wie T-20 an erster Stelle). `doubleOut=false` → `null` (Feature
ist auf Double-Out zugeschnitten).

**State:** `GameUiState.Playing` um `checkout: List<Dart>? = null` erweitert (nur für den aktuellen
Werfer, nicht per `PlayerScoreUi`). **`GameViewModel`** berechnet ihn in `buildPlaying` aus dem Rest
des aktuellen Werfers via `config.doubleOut`. Der Checkout wird dann an die `DartKeypadContent`-Komponente
durchgereicht.

**UI — Slot-Integration:** Neue pure Funktion `slotContents(thrownDarts, checkout, slotCount)` in `ui/input/DartKeypad.kt`
ordnet die geworfenen Darts und den Checkout-Vorschlag auf die Slots zu. Sie definiert ein `sealed interface SlotContent`
mit drei Zuständen: (1) `Thrown(dart)` — ein tatsächlich geworfener Dart im secondaryContainer;
(2) `Ghost(dart)` — ein vorgeschlagener Dart (kursiv, **grau statt secondaryContainer**, Alpha-Reduktion),
nur falls der Vorschlag vollständig passt; (3) `Empty` — leerer Slot. Die `SlotTile`-Composable rendert die drei
Zustände unterschiedlich: `Thrown` normal, `Ghost` mit `FontStyle.Italic` und dezenteren Farben (`surfaceVariant`),
`Empty` mit Platzhalter-Text. **Layout-Stabilität:** Ghost und Empty nutzten die **gleiche Hintergrundfarbe**
(`surfaceVariant`), daher kein Layout-Sprung, wenn ein Geist durch einen tatsächlichen Wurf ersetzt wird.

**Barrierefreiheit:** TalkBack-Label für Geist-Slots via neuer String `keypad_cd_slot_ghost` (Format
„Vorschlag Dart %1$d: %2$s" mit ausgeschriebenen Dart-Namen via `dartSpokenLabel()`). Entfernte Strings:
`game_checkout_value` (alt. UI-Anzeige „Checkout: ...") und `game_checkout_cd` (alt. TalkBack-Prefix).
Kein separates `liveRegion` — die Slot-Geister sind stille Hinweise, da die Werfer-Karte über `liveRegion=Polite`
bereits den aktuellen Rest ansagt.

**Tests:** Neue Datei `DartKeypadSlotsTest.kt` (21 Tests) prüft host-seitig, rein JUnit:
- Fit-Regel: Geister erscheinen nur bei `checkout.size <= freeSlots` (Bugfix-Beleg).
- Slot-Zuordnung über alle Kombinationen (0–3 Darts geworfen, Checkout 1–3 Darts).
- Grenzfälle: Checkout passt nicht → alle freien Slots bleiben Empty; kein Checkout → alle freien Slots Empty.
- Wiederholte Aufrufe liefern dieselbe Zuweisung (deterministisch).
Neue ViewModel-Tests (`GameViewModelTest`) prüfen: Checkout wird für den aktuellen Werfer berechnet,
aktualisiert sich live pro Dart, bleibt bei `doubleOut=false` immer `null`. Suite grün — **438 Tests gesamt** (inkl.
bestehender CheckoutTest 12 Tests + neue DartKeypadSlotsTest 21 Tests). `test`, `lint`, `assembleDebug`
BUILD SUCCESSFUL, kein Schema-Drift.

**Geänderte/entfernte Komponenten:** `CheckoutHint`-Composable aus `GameScreen.kt` entfernt (Animationsimporte auch
entfernt: `expandVertically`, `fadeIn`, `fadeOut`, `shrinkVertically`). Imports `dartShortLabel`/`dartSpokenLabel`
aus `GameScreen` entfernt (jetzt nur in `DartKeypad` / `SlotTile` genutzt).

### Bugfixes / Robustheit

**Undo über abgeschlossene Aufnahmen/Spielerwechsel ermöglichen (Cross-Turn-Undo, Replay-Ansatz)** — Aus dem
Geräte-Test Phase 2 (Samsung S25) kam das Feedback: Undo war bisher auf die **laufende Aufnahme beschränkt**,
was bei Frustrationsfällen (z.B. Rest 1 → Bust erkannt) Nutzer zum Neustart des ganzen Matches zwingt. **Produktentscheidung
(Orchestrator):** Undo spult unbegrenzt innerhalb des laufenden Legs zurück — über Aufnahme- und Spielerwechsel-Grenzen
hinweg. **Leg-Grenze bleibt Undo-Grenze.** 1 Undo-Schritt = 1 Dart (nicht pro Aufnahme). Auf `LegWon`/`MatchWon`-Panels
kein Undo.

**Umsetzung (Replay-Ansatz):** `MatchEngine` hält neue `legDartHistory: List<Dart>` (alle akzeptierten Darts des
laufenden Legs). `undoLastDart()` poppt den letzten Dart, erzeugt alle `LegEngine`-Instanzen frisch, setzt
`currentPlayerIndex = legStartIndex` und spielt die verkürzte Historie deterministisch neu durch — Aufnahme-Bündelung,
Bust-Revert und Spielerwechsel reproduzieren sich dadurch von selbst (die `X01Mode`-Logik ist pur). Historie wird bei
Leg-Wechsel/Match-Ende geleert. Zentrale Funktion `applyDartCore` extrahiert (teilt sich zwischen `applyDart` und
Replay-Loop, No-Code-Duplizierung). `dartsThrownInCurrentLeg` neu exponiert.

**Bewertete Alternativen (für ADR-0021):**
- (a) **Snapshot-Stack** — je Dart einen Snapshot speichern: mehr Speicher (O(N×Größe)), braucht Restore-Konstruktoren,
  wartungsanfällig bei Erweiterung → abgelehnt.
- (c) **Inverse Operationen** — je Dart Umkehrung berechnen (z.B. Rest + Value = alter Rest): Bust-Revert nicht
  invertierbar, fragile → abgelehnt.
- **(b) Replay gewann:** Deterministische Engine erzeugt gleichen Zustand aus gleicher Dart-Folge. Aufnahme-Verwaltung,
  Bust-Revert und Spielerwechsel sind Engine-intern — reproduzieren sich automatisch bei Replay.

**Persistenz-Konsistenz:** `TurnDao.deleteById` + `MatchRepository.deleteTurn` (über existierendem CASCADE) hinzugefügt.
`GameViewModel.persistTurn` liefert jetzt `Deferred<Long>` (nicht blocking), `completedTurns: MutableMap<Long, Deferred<Long>>`-Stack je Leg
gepuffert. Cross-Turn-Undo wartet auf die gepufferte `Deferred` vor dem Delete (race-frei). `turnIndex` bleibt lückenlos,
`lastTurnByPlayer`/`legDartsByPlayer` werden nachgeführt. **Kein Schema-Drift** (DB bleibt v2).

**UI-Änderung:** Neues Feld `canUndo` in `GameUiState.Playing` (= Darts im Leg > 0), durchgereicht bis `UndoKey`.
Undo-Button ist damit auch direkt nach Spielerwechsel aktiv. **Bewusste Verhaltensänderung:** Zwei alte Tests, die
„nach Spielerwechsel kein Undo" festschrieben, wurden umgestellt. Nebenbei-Bugfix: Rückgabewert von
`matchEngine.undoLastDart()` wurde vorher ignoriert.

**Tests:** 470 gesamt grün (Implementer-Basis + 12 Härtungstests: kompletter Leg-Rewind + Determinismus, Undo im 2. Leg
mit Starter-Rotation, 3 Spieler/Bust-Serien, Interleaving, Mehrfach-Cross-Turn-Undo mit DB-Löschung, dartsUsed-Korrektheit
nach Undo+Neuwurf, LegWon/onNewLeg-Randfälle). `test`, `lint`, `assembleDebug` BUILD SUCCESSFUL, kein Schema-Drift.
Siehe [ADR-0021](decisions/0021-undo-cross-turn-replay.md) für Entscheidungs-Detail und ADR-0014 Update (In-Turn-Undo-Einschränkung abgelöst).

### Phase 4 — Weitere Spielmodi

**Modus-Infrastruktur (Gegner-Lesezugriff, Katalog, UI-Abstraktion)** — Phase 4 (Weitere
Spielmodi) beginnt mit einer zweiteiligen Umsetzung: **PR A** (diese) etabliert generische
Infrastruktur, damit weitere Modi rein additiv andocken; **PR B** folgt mit Cricket-Implementierung.

**Gegner-Lesezugriff statt State-Kopie:** Cricket braucht Gegner-Zustände für Punktevergabe/Sieg-Logik.
Lösung: `GameMode.applyDart(…, opponents: List<S> = emptyList())` — lesender Provider, Modi
entscheiden, ob genutzt. `LegEngine` erhält einen `opponents`-Provider; `MatchEngine` speist an
allen drei Erzeugungsstellen (Init Leg, `onNewLeg`, Undo-Replay) die Gegner-Zustände live durch.
**Cross-Turn-Undo-Korrektheit:** Referenzmodell-getestet — Gegner-Provider liefert auch im Replay
die korrekten Zustände (14 neue Härtungstests decken das ab).

**`GameModeCatalog`:** Registry aus `GameModeInfo(key, usesStartScore, usesDoubleOut)` — Metadaten,
keine `GameMode`-Instanzen. Typisierte Auflösung (wo `S` dann bekannt wird) lebt **einzig** im
`provideFactory`-`when` (kein Multicast-Typecheck, keine `instanceof`-Karussel). Unbekannter Key
→ `IllegalArgumentException`.

**UI-Abstraktion:** Sealed `PlayerBoardUi` (X01/Cricket/…), `ModeUiAdapter<S>` für Modi-spezifisches
Board-Rendering + Checkout-Optionen. `GameViewModel<S>` generisch injiziert mit Adapter, nicht länger
X01-fest.

**Setup:** `modeKey: String` durchgereicht (statt Konstante `MODE_TYPE="X01"`). `ModeSection` im Setup,
sichtbar wenn `catalog.modes.size > 1` (heute: unsichtbar, nur X01). `StartScore`-/`DoubleOut`-Sections
an Katalog-Flags gebunden (Cricket: beides `false` → keine Sections).

**Tests:** **492 grün** — alle 313 bestehenden X01-Regressionstests unverändert (Messlatte:
X01-Verhalten identisch), plus 14 neue Härtungstests für Gegner-Provider (exakt/live/nach
Leg-Wechsel/Undo-Replay), X01-Ignoranz, Factory-Randfälle (Case-Sensitivität, leerer Key).
`test`, `lint`, `assembleDebug` BUILD SUCCESSFUL, kein Schema-Drift.

**Design-Entscheidungen:** Siehe [ADR-0022](decisions/0022-modus-infrastruktur.md) (Gegner-Provider-Ansatz
vs. Alternativen, Katalog ohne Instanzen, ModeUiAdapter, 2-PR-Schnitt, Phase-4-Orientierung).

**Standard-Cricket-Modus (erster konkreter Katalog-Modus)** — Mit der Infrastruktur aus ADR-0022
erfolgt jetzt **PR B**: der erste echte zusätzliche Spielmodus neben X01. Cricket unterscheidet
sich fundamental — feldweise Marks-Tracking (15–20, Bull 25), gegnerabhängige Punktevergabe
(Overflow bringt Punkte nur, wenn Gegner das Feld noch offen haben), Feld-Schließungslogik
(3 Marks = zu), Leg-Sieg wenn alle Felder geschlossen UND Punkte ≥ alle Gegner.

**Regeln:** Kurz zusammengefasst:
- In Play: Felder 15, 16, 17, 18, 19, 20, 25 (Bull). Alle anderen No-Ops.
- Marks pro Treffer = `dart.multiplier` (Single 1, Double 2, Triple 3; Bull Single 1, Doppel-Bull 2).
- Feld geschlossen bei 3 Marks (gekappt).
- Overflow (Schließen + Punkte zugleich): `toClose = min(marks, 3 - current)`,
  `overflow = marks - toClose`, Punkte = `overflow × Feldwert`, aber nur wenn
  `overflow > 0` UND (keine Gegner ODER mindestens ein Gegner hat Feld offen) — die Gegner-abhängige
  `scorable`-Regel.
- Kein Bust, kein Checkout.
- Leg-Sieg: alle Felder geschlossen UND `points ≥ all opponents.points` (solo: nur Felder geschlossen).

**Neue Code-Dateien:**
- **Domain:** `CricketState` (Marks pro Feld, Punkte), `CricketMode : GameMode<CricketState>` (reine Regeln).
- **UI:** `CricketUiAdapter : ModeUiAdapter<CricketState>` (Board/Checkout-Abstraktion),
  `PlayerBoardUi.Cricket(fields: List<CricketFieldUi>, points: Int)` sealed subtype.
- **Katalog:** `GameModeCatalog` erweitert um `GameModeInfo("CRICKET", false, false)` — Cricket kennt
  StartScore/DoubleOut nicht, Flags auf `false` → Setup blendet Sections aus.
- **ViewModel:** `GameViewModel.provideFactory` wächst um `CRICKET`-Branch (erzeugt `GameViewModel<CricketState>`).
- **UI-Rendering:** `MatchScoreboard` (bereits generisch aus ADR-0022) rendert Cricket-Karten über
  `PlayerBoardUi.Cricket`-when-Arm: 7 Felder (20→15→Bull), Marks als Canvas-Symbole (Schrägstrich/Kreuz/
  eingekreistes Kreuz, Strichfarbe = `contentColor`), Punkte Hero-Wert, zusammengesetzte `contentDescription`.

**Tests:** 37 neue Cricket-Tests:
- `CricketModeTest` (12 Tests) — Happy Path (Felder schließen, Overflow, gegnerabhängige Wertung, Leg-Sieg).
- `CricketModeEdgeCasesTest` (22 Tests) — Randfälle (No-Op, leere Gegnerliste Solo, mehrspieliges Punkte-Vergleich).
- `CricketMatchIntegrationTest` (3 Tests) — Engine-Verdrahtung (Gegner-Provider-Live-Read, Spielerwechsel nach 3 Darts, No-Bust).

**Gesamte Test-Suite:** **532 grün** (495 bestehende X01-/Infra-Tests unverändert + 37 neue Cricket-Tests).
X01 bleibt völlig unverändert — Regressionssicherheit garantiert.

**Bewusst zurückgestellt (Backlog):** Cut-Throat-Variante, „totes Feld"-Dimming (visuelles Feedback,
dass Feld für alle geschlossen), 1–14-Tasten im Cricket ausblenden, dedizierte Cricket-State-Persistenz
nach App-Neustart. Siehe [ADR-0024](decisions/0024-standard-cricket-katalog-modus.md).

**Design-Entscheidungen:** Siehe [ADR-0024](decisions/0024-standard-cricket-katalog-modus.md) (Cricket-Regeln,
rein additives Code-Docking, Gegner-abhängige Wertung via ADR-0022-Infrastructure, Backlog-Punkte).

### Doku — Firebase-/Online-Vorhaben (Phase 7)

**Dokumentation der optionalen Firebase-Online-Schicht** — Tom hat in Phase 7 
eine bewusste Produktentscheidung getroffen: TomsDarts wird um optionale 
Online-Features erweitert (Login via Google Sign-In, Echtzeit-Online-Multiplayer, 
globales Leaderboard, Freunde-System, Freunde-Leaderboards). Gleichzeitig wird 
Google AdMob-Werbung **ausschließlich im Online-Modus** realisiert; der 
Offline-Kern bleibt vollständig werbe- und trackingfrei. Diese Entscheidung 
weicht das bisherige absolute Prinzip „keine Tracking-/Analytics-Abhängigkeiten" 
bewusst auf (nur AdMob-Ad-Tracking im Online-Modus zulässig, Firebase Analytics/Crashlytics 
explizit ausgeschlossen).

**Geänderte/neue Dateien:**
- **ADR-0023** (`docs/decisions/0023-firebase-optionale-online-schicht.md`): 
  Zentrale Architektur-Entscheidung. Festgehalten: Offline-Kern garantiert 
  (garantiert, werbefrei, trackingfrei), Online-Features strikt opt-in 
  (Firebase Auth/Firestore/Realtime DB/Cloud Functions, kein Login-Zwang, 
  kein Feature-Verlust ohne Konto). Google AdMob nur im Online-Modus; 
  Ad-Tracking bewusst zugelassene Ausnahme. Konsequenzen: Neue Dependencies 
  erst mit Phase 7, Datenschutz-Updates (Privacy Policy, Play-Store-Data-Safety), 
  DSGVO/Serverregion.

- **FIREBASE.md** (`docs/FIREBASE.md`): Konzeptdoku zur Online-Schicht. 
  Gliederung: Grundprinzip (offline garantiert, online opt-in); Features 
  detailliert (Login, Online-Multiplayer, Leaderboards, Freunde); 
  Firebase-Produktzuordnung (Auth, Firestore, evtl. Realtime DB / Cloud Functions, 
  kein Analytics/Crashlytics); Werbung (AdMob nur online, UMP-Consent, 
  Verhältnis zu Tracking-Prinzip); Verhältnis zum Offline-Kern (Room = Source 
  of Truth, Sync opt-in, lokale Matches auch online persistiert); Datenschutz 
  (Privacy Policy, Play-Store-Data-Safety, DSGVO, Konto-Löschung); Offene Fragen 
  (Firestore vs. Realtime DB, Disconnect-Handling, Leaderboard-Metriken, 
  Kosten/Free-Tier, Firebase-SDK in allen Flavors oder Flavor-Trennung, Ad-Formate, 
  personalisiert vs. nicht-personalisiert).

- **ROADMAP.md Phase 7** (`docs/ROADMAP.md`, neue Phase): 15 atomare Tasks 
  festgehalten — Firebase-Projekt + Gradle, Auth (Google Sign-In), Konto-Mapping, 
  Firestore-Gerüst, Freunde-Modell + Screen, Stats-Upload, Leaderboard 
  (global + Freunde), AdMob-Integration, Online-Match (Datenmodell, Lobby, 
  Screen-Anbindung, Disconnect-Handling), Datenschutz-Doku. Jede Task mit 
  Link auf FIREBASE.md-Anker oder ADR.

- **CLAUDE.md Prinzipien** (`CLAUDE.md`): Präzisierung der Produktprinzipien. 
  Alt: „Kein Login/Backend"; neu: „Offline-Kern garantiert" (Kern setzt 
  niemals Netz/Cloud/Konto voraus, werbe-/trackingfrei) + „Online strikt opt-in" 
  (Firebase reine Zusatzschicht, kein Zwang). Alt: „Keine Tracking-Abhängigkeiten"; 
  neu: „Werbung/Tracking nur im Online-Modus" (Offline frei, Online mit 
  AdMob-Tracking bewusst zugelassen). Lokale Persistenz erweitert: Room bleibt 
  Source of Truth, Cloud-Daten opt-in-Ergänzung. Konventionen: 
  „Offline-Prinzipien" → „Produktprinzipien".

- **Update-Hinweise in ADRs 0001, 0015, 0017**: Jede Datei erhielt einen 
  **Update (ADR-0023):**-Absatz direkt unter dem Status, um die neuen 
  Konsequenzen klarzustellen:
  - **ADR-0001** (Profile): Offline-Kern bleibt garantiert; Firebase Login + 
    Online-Features reine Zusatzschicht, lokale Profile bleiben Basis.
  - **ADR-0015** (Mehrspieler): Lokaler Mehrspieler unverändert; Online-Multiplayer 
    kommt als zusätzlicher Modus hinzu.
  - **ADR-0017** (Play Store): Play-Store-Data-Safety-Angaben müssen mit Phase 7 
    nachgezogen werden (Ad-Datenerfassung, UMP-Consent, Serverregion).

- **docs/decisions/README.md** (Index): Neue Zeile für ADR-0023.

- **docs/README.md** (Wegweiser): Neue Zeile für FIREBASE.md; Roadmap-Beschreibung 
  „Phasen 1–6" → „Phasen 1–7".

**Entscheidungs-Verhältnis zu bisherigen ADRs:**
- ADR-0001 (Profile): Bleibt gültig, präzisiert durch ADR-0023 (Offline-Kern garantiert).
- ADR-0009 (Persistenz Room): Bleibt gültig, Room weiterhin Source of Truth.
- ADR-0015 (Mehrspieler): Bleibt gültig, lokaler Modus unverändert, Online-Multipayer kommt hinzu.
- ADR-0017 (Play Store): Bleibt gültig, aber Play-Store-Angaben bei Phase 7 anpassen.
- ADR-0005 (Analytics): Wird wahrscheinlich bei Phase 7 erweitert (Leaderboard-Kennzahlen definieren).

**Bewusste Aufweichung des Tracking-Prinzips:**
Das bisherige absolute Prinzip aus CLAUDE.md „Keine Tracking-/Analytics-/Telemetrie-Abhängigkeiten" 
wird bei der Firebase-Integration bewusst **aufgeweicht, aber gezielt begrenzt**:
- **Offline-Kern: Unverändert werbe- und trackingfrei.** Keine Ad-Bibliothek geladen, 
  kein Ad-SDK beim Programmstart, keine Telemetrie.
- **Online-Modus: AdMob-Werbung + Ad-Tracking akzeptiert.** Ads erfordern Tracking 
  (Impressionen, Klicks, zielgruppen-basierte Anpassung). Das ist marktüblich und 
  vom Nutzenden bewusst opt-in (durch Authentifizierung / Online-Nutzung).
- **Firebase Analytics / Crashlytics weiterhin ausgeschlossen.** Keine 
  Event-Telemetrie über Nutzerverhalten, keine Crash-Erfassung — nur die 
  funktionalen Firebase-Services (Auth, Firestore, Live-Sync).

Damit bleibt TomsDarts einem „Privacy-First"-Ansatz treu: der Offline-Kern 
ist ein vollständiges, funktionales Produkt ohne jede Tracking-Abhängigkeit, 
und Online-Features sind rein optional — Nutzer bestimmen selbst, ob sie sich 
anmelden und damit Werbung/Tracking akzeptieren.

### Kontrollpause nach dem dritten Dart (Turn-Review, Nutzer-Feedback)

**Kontrollpause nach regulärem 3-Dart-Aufnahmeende (UX-Feinschliff)** — Nutzer-Feedback 
aus Geräte-Tests: Der Spielerwechsel nach dem dritten Dart erfolgte sofort, ohne dass 
der Werfer die geworfenen Darts überprüfen konnte. Besonders bei ähnlichen Zahlbereichen 
(z.B. T20 vs. T19) ergab sich Verunsicherung.

**Umsetzung:** Rein VM/UI-seitig (Engine unverändert, ADR-0014/ADR-0021 bleiben gültig):
- Nach regulärem 3-Dart-Ende wird der Post-Wechsel-Snapshot zurückgehalten (`pendingSnapshot`).
- Das ViewModel setzt einen `TurnReviewUi`-State (Werfer, Darts, Summe, nächster Spieler).
- Ein pausierbarer Timer (`TURN_REVIEW_MILLIS = 1500L`) startet; nach ~1,5 s wird `onContinue()` 
  automatisch aufgerufen.
- Der Nutzer kann sofort „Weiter" drücken (Skip) oder „Korrigieren" (ruft `onUndo()` auf).
- `onContinue()` ist idempotent — Weiter-Tap und Timer-Ablauf sind reihenfolge-unabhängig.
- `onUndo()` während der Pause bricht die Pause ab und öffnet die abgeschlossene Aufnahme 
  wieder (Cross-Turn-Replay via ADR-0021); nach Korrigieren + erneutem 3. Dart startet 
  eine neue Pause.
- **Tritt NUR auf** bei regulärem 3-Dart-Ende; **nicht** bei Bust, Checkout, oder Leg-/Match-Gewinn.

**UI-Block während der Pause:**
- `TurnReviewContent` (private Composable in `GameScreen.kt`) ersetzt temporär den Keypad-Bereich.
- Sichtbar: Titel „Aufnahme beendet", Darts-Reihe (via `ThrownDartsRow` mit `ThrownDartTile`-Kacheln,
  zeigt Kurzlabel wie „T20", „D15"), prominente Summe „Aufnahme: X", dünne Progressbar (Timer-Visual).
- „Nächster Spieler"-Label (Ankündigung).
- Werfername: nicht sichtbar als Hero-Text, sondern in der `contentDescription` + Scoreboard-Hervorhebung.
- Buttons: „Weiter" (primär), „Korrigieren" (sekundär).
- Eingaben (Zahl, Bull, Double/Triple) sind während der Pause gesperrt.
- Scoreboard bleibt sichtbar, Werfer bleibt hervorgehoben → kein visueller Sprung.

**Persistenz:** Throw-Stack wird sofort nach Dart 3 persistiert (ADR-0004 unverändert).

**GameViewModel-Erweiterung:**
- Neue `onContinue()`-Methode (idempotent, Guard über `pendingSnapshot`).
- Neue `pendingSnapshot: MatchSnapshot<S>?`-Variable (Post-Wechsel-Snapshot-Zurückhalten).
- Neue `turnReviewJob: Job?`-Variable (Timer-Job).
- Turn-Abschluss-Logik forkiert: regulär 3-Dart → Pause + Timer, Bust/Gewinn → Normal-Wechsel.
- `onUndo()` erweitert: Cancel turnReviewJob, Verwerfen pendingSnapshot, bestehende Undo-Logik.

**UI/State-Erweiterung:**
- Neue `TurnReviewUi`-Datenklasse (throwerName, darts, turnSum, nextPlayerName).
- `GameUiState.Playing.turnReview: TurnReviewUi?` (neues Feld).
- Neue private `TurnReviewContent`-Composable in `GameScreen.kt` (Pause-Block).
- Neue öffentliche `ThrownDartTile`- und `ThrownDartsRow`-Composables in `ui/input/DartKeypad.kt`
  (Darts-Kacheln mit Kurzlabel + Reihe).
- `GameScreenCallbacks.onContinue()` (neuer Callback).
- 5 neue Strings: `game_turn_review_title`, `game_turn_review_next`, 
  `game_turn_review_continue`, `game_turn_review_correct`, `game_turn_review_cd`.

**Test-Auswirkungen:**
- **Semantikänderung bestehender Tests:** VM-Tests, die reguläre 3-Dart-Abschlüsse erwarteten, 
  wurden aktualisiert: Statt sofortem Spielerwechsel wird `turnReview` geprüft, danach 
  `onContinue()` aufgerufen oder Timer abgelaufen (via `advanceTimeBy`).
- **Neue Hardening-Tests:** 8 Tests in `GameViewModelTurnReviewHardeningTest.kt`:
  - Tap-vs-Timer-Reihenfolge-Unabhängigkeit (Weiter vor Timer, danach).
  - Eingabe-Sperre während Pause.
  - Undo während Pause → Aufnahme wieder offen.
  - Erneute Pause nach Korrigieren + Dart 3.
  - Pause tritt nicht bei Bust/Checkout/Gewinn auf.
- **Implementer-Tests:** 5 Basis-Tests (Happy Path).
- **Gesamtsuite:** 575 Tests grün (bestehende Tests + 13 neue).

**Geänderte/neue Dateien:**
- **ADR-0026** (`docs/decisions/0026-turn-review-kontrollpause.md`): Zentrale Entscheidung. 
  Kontext (Nutzer-Feedback), Entscheidung (VM/UI-Pause, Timer, onContinue, Grenzen), 
  Konsequenzen (VM-Erweiterung, UI-Composables, Test-Semantik-Änderungen).
- **Update-Hinweise in ADRs 0003, 0014, 0021:** Kurze Verweise auf ADR-0026.
- **docs/decisions/README.md:** Neue Zeile für ADR-0026.
- **docs/ROADMAP.md:** Neue Sektion „UX-Feinschliff (Nutzer-Feedback)" mit zwei Einträgen 
  (Kontrollpause [erledigt, aber noch nicht gehakt], Undo-Gewonnen [offen]).
- **GameUiState.kt:** TurnReviewUi + turnReview-Feld + onContinue-Callback.
- **GameViewModel.kt:** onContinue(), pendingSnapshot, turnReviewJob, Timer-Logik, 
  Turn-Abschluss-Forking.
- **GameScreen.kt:** neue private Composable TurnReviewContent + Integrations-/Eingabe-Sperre-Logik.
- **DartKeypad.kt:** neue öffentliche Composables ThrownDartTile + ThrownDartsRow (Darts-Kacheln +
  Reihe); Eingabe-Sperre während turnReview.
- **strings.xml:** 5 neue Strings (game_turn_review_*).
- **Tests:** 5 Basis-VM-Tests (Implementer), 8 Hardening-Tests (Tester), 
  Semantik-Anpassungen an bestehenden VM-Tests.

**Entscheidungs-Verhältnis zu bisherigen ADRs:**
- ADR-0003 (Eingabe-Ziffernblock): Sperr-Logik ergänzt durch Pause-Sperre.
- ADR-0014 (Engine-Eingabe-Kopplung): VM-Snapshot-Verzögerung ist rein UI-seitig, Engine 
  unverändert.
- ADR-0021 (Cross-Turn-Undo): onUndo() erweitert, um Pause abzubrechen; Undo-Grenzen 
  (Leg-Grenze) bleiben gültig.

**Bewusst offen / Backlog:**
- Pause auch bei Bust-Banner (nicht Teil dieser Entscheidung).
- Cricket/Around-the-Clock nur indirekt getestet (Pause ist modus-agnostisch, X01 ist 
  Testfokus).

### UX-Feinschliff: Undo im Gewonnen-Zustand (Leg-/Match-Gewinn)

**Zusammenfassung:** Revidiert ADR-0021 — eine falsche letzte Eingabe, die fälschlicherweise
zum Leg-/Match-Sieg führt, ist jetzt rücknehmbar, bis zum Commit-Zeitpunkt
(onNewLeg / nächster Dart). Nutzer-Feedback: Auf Sieg-Panels fehlte ein Undo-Button
(„man ist gefesselt"). **Hybrid-A′-Modell:** Zähler sofort, Leg-Reset aufgeschoben.

**Engine (`MatchEngine.kt`):** 
- Neue `pendingLegTransition: PendingLegTransition?` (NEXT_LEG/NEXT_SET/MATCH_END) — markiert den
  kommenden, noch nicht durchgeführten Wechsel.
- Private `LegBaseline` (Parameter: `legsWonInSet`, `setsWon`, `setNumber`, `legNumber`, `startIndex`) 
  — speichert die vor dem Sieg gültigen Zähler, Nummern, legStartIndex für Restore.
- Neu public `commitLegTransition(): Boolean` — führt den aufgeschobenen Leg-Reset durch 
  (LegEngine austauschen, `legDartHistory.clear()`).
- `undoLastDart()` erweitert: Befindet sich `pendingLegTransition != null`, wird die Baseline 
  restauriert, `isMatchWon=false`/`matchWinnerId=null` gesetzt, danach der normale Replay-Block 
  ausgeführt → Sieg wird rückgängig gemacht.
- **Lazy-Commit:** `applyDart` committed einen offenen Wechsel automatisch vor der nächsten 
  Dart-Verarbeitung. Weiterspielen ohne `onNewLeg` wird konsistent behandelt; der Sieg wird 
  dann endgültig.
- **Sicherheitsguard:** `undoLastDart` hat expliziten Guard (`isMatchWon && pendingLegTransition==null`)
  — dies ist ein bewusst unerreichbares Sicherheitsnetz (da `isMatchWon` stets mit 
  `pendingLegTransition == MATCH_END` einhergeht, nie `null`).

**VM (`GameViewModel.kt`):**
- Neue private `pushWinTurn(legId, throwerId, endedTurnIndex, bust, legSnapshot)`-Methode: 
  Bucht Sieg-Turn mit Deferred-Handling (gibt `Deferred<Long>?` zurück).
- Neue `winFinalizeJob: Job?` — puffert die asynchronen Insert-Operationen des Sieg-Turns.
- Sieg-Zweige (nach `applyDart` Sieg erkannt) rufen jetzt `pushWinTurn(...)` auf und setzen Sieg-Flags.
- `lastTurnByPlayer` wird **nicht** für Sieg-Turns gesetzt (gesondert behandelt).
- Neu public `onUndoWin()` — nur von `LegWon`/`MatchWon` aus aufrufbar:
  1. Re-Entrancy-Schutz: `undoWinInProgress` wird synchron auf `true` gesetzt, im `finally` 
     zurückgesetzt; zweiter Tap während laufendem Undo ist No-op. Zusätzlich 
     `winFinalizeJob.join()` + Zustands-Re-Check.
  2. `matchEngine.undoLastDart()` → Sieg-Dart zurück, Baseline restauriert.
  3. Persistenz-Rückbau: `updateLeg(endedAt=null, winnerId=null)`, bei MatchWon zusätzlich 
     `updateMatch(...)`, danach `deleteTurn` (Sieg-Turn + Throws via CASCADE).
  4. `legDartsByPlayer--` (Zähler-Korrektur).
  5. Zurück in `Playing` mit geöffnetem Ziffernblock.
  6. **Keine Kontrollpause dabei** — Replay braucht keinen neuen Timer.
- `onNewLeg()` ruft vorab `commitLegTransition()` auf (committed den Sieg endgültig).
- **Kein Schema-Drift:** `Leg`/`Match` hatten bereits nullable `endedAt`/`winnerId`.

**UI (`GameScreen.kt`/`GameUiState.kt`/`strings.xml`):**
- Neuer Callback `onUndoWin: () -> Unit`.
- `LegWonContent`: Neuer OutlinedButton „Sieg zurücknehmen" (zwischen „Nächstes Leg" / „Zurück",
  top=24 dp Abstands-Block gegen Fehltipp).
- `MatchWonContent`: Neuer OutlinedButton „Sieg zurücknehmen" (vor „Zurück").
- **Kein Bestätigungsdialog** — Undo ist selbst reversibel; Dialog würde Friction erhöhen 
  (siehe ADR-0027).
- Scroll-Fix: Beide Sieg-Panels mit `verticalScroll` erweitert (volle Seite kann wischen).
- Neue Preview „Leg gewonnen (Querformat)".
- 2 neue Strings: `game_won_undo` („Sieg zurücknehmen"), `game_won_undo_cd` (ContentDescription).

**Tests:**
- **Engine-Tests bewusst umgeschrieben:** 7 Tests über drei Dateien (`MatchEngineTest`, 
  `MatchEngineEdgeCasesTest`, `MatchEngineUndoHardeningTest`), die „Undo nach Sieg = No-Op" 
  festschrieben, wurden auf neues Verhalten umgestellt.
- **Neue Hardening-Tests:**
  - `MatchEngineWinUndoHardeningTest.kt`: Win-Undo-Grundlagen, Pending-State-Kohärenz,
    Lazy-Commit-Trigger, tieferer Undo mit anderem Gewinner, Rundreise-Invarianzen über mehrere Runden,
    Set-/Match-Grenzen, ATC-Smoke-Test (modus-agnostisch).
  - `GameViewModelWinUndoHardeningTest.kt`: Persistenz-Rückbau (Leg/Match/Turn-Update),
    Re-Entrancy-Schutz (sequenzieller No-op bei Doppel-Tap), Kontrollpause-Wechselwirkung, 
    onUndoWin-Konsistenz, Rundreise-Invarianzen über 3 Undo-Zyklen, Set-/Match-Grenzen, 
    Lazy-Commit ohne Doppelzählung.
- **Gesamtsuite:** 597 Tests grün (bestehende 575 + 22 neue für Win-Undo-Härtung).

**Geänderte/neue Dateien:**
- **ADR-0027** (`docs/decisions/0027-undo-im-gewonnen-zustand.md`): Vollständige Entscheidung 
  (Kontext, Hybrid-A′-Modell, Engine-/VM-/UI-Seite, Design-Wahl gegen Dialog, Konsequenzen).
- **ADR-0021 Update:** Hinweis auf ADR-0027 Revision (Undo-Grenzen aufgehoben).
- **docs/decisions/README.md:** Neue Zeile für ADR-0027.
- **docs/ROADMAP.md:** Zeile „Undo im Gewonnen-Zustand" um ADR-Link ergänzt.
- **MatchEngine.kt:** `pendingLegTransition`, `LegBaseline`, `commitLegTransition()`, 
  `undoLastDart()` erweitert, Lazy-Commit, Sicherheitsguard.
- **GameViewModel.kt:** `pushWinTurn()`, `winFinalizeJob`, Sieg-Zweige, `onUndoWin()`, 
  `onNewLeg()` pre-commit.
- **GameScreen.kt:** `onUndoWin` Callback, neue Buttons auf `LegWonContent`/`MatchWonContent`,
  `verticalScroll`, Preview.
- **GameUiState.kt:** Neuer Callback `onUndoWin` in `GameScreenCallbacks` ergänzt.
- **strings.xml:** 2 neue Strings (`game_won_undo`, `game_won_undo_cd`).
- **Tests:** 7 Umschreibungen, 15 neue Hardening-Tests.

**Offen / Zukunftsnotiz:**
- **Statistik-Reopen:** Falls eine künftige Statistik-Schicht auf abgeschlossene Legs reagiert
  (z.B. `endedAt != null`-Trigger), ist `onUndoWin` ein Reopen-Fall. Heute existiert keine 
  solche Schicht.

**Verweise:**
- [ADR-0027](decisions/0027-undo-im-gewonnen-zustand.md) — Zentrale Entscheidung.
- [ADR-0021](decisions/0021-undo-cross-turn-replay.md) — Replay-Modell (unverändert, nur 
  Grenzen revidiert).
- [ADR-0026](decisions/0026-turn-review-kontrollpause.md) — Kontrollpause bleibt orthogonal.

### Phase 4 — Leg-Ende ohne Werfer-Sieg (Infrastruktur für rundenbasierte Modi)

**Zusammenfassung:** Shanghai und andere rundenbasierte Modi enden nach fester Rundenzahl per
Punktvergleich — nicht per Werfer-Sieg. Die bisherige `GameMode`-Architektur kannte nur
`legWon: Boolean` (Werfer gewinnt direkt). Neue Vertragserweiterung: `legEnded: Boolean` +
`legScore(state): Int` erlauben Modi, das Leg zu beenden und den Gewinner via Rangvergleich
zu überlassen. **Additive Erweiterung:** Bestehende Modi (X01, Cricket, Around the Clock)
sind völlig unberührt.

**Domänenlogik (`game/` Paket):**
- **`DartOutcome<S>`:** Neues Feld `legEnded: Boolean = false` (default für Rückwärts-Kompatibilität).
  Invariante: höchstens eines der drei Flags ist `true` (paarweise exklusiv).
- **`GameMode<S>`:** Neue Methode `fun legScore(state: S): Int = 0` — Rangwert eines Spielers
  für den Gewinner-Vergleich bei Leg-Ende ohne Werfer-Sieg. Engine konsultiert diese NUR bei
  `legEnded == true`.

**Engine-Seite (`game/engine/`):**
- **`LegEngine<S>`:** 
  - Neues privates Flag `legEnded: Boolean = false`.
  - Neue Eigenschaft `isLegEnded: Boolean` (öffentlich) — Signal: „Leg ist entschieden, aber
    nicht zwingend durch diesen Spieler."
  - Neues privates `legClosed: Boolean = legWon || legEnded` — gemeinsamer Check, sperrt
    weitere Darts nach beiden Sieg-Szenarien.
  - `applyDart` erweitert: Wenn `outcome.legEnded` meldet, Zustand wie regulär aktualisieren,
    aber Aufnahme sofort beenden (auch bei `< 3` Darts), `legEnded`-Flag setzen, Leg sperren.
  - `startNewTurn` und `undoLastDart` prüfen beide `legClosed` (nicht nur `isLegWon`).
  - `LegEngineSnapshot` bleibt unverändert (enthält weiterhin nur `isLegWon`); KDoc präzisiert:
    „Bei `legEnded` bleibt `isLegWon` false; wer gewinnt, meldet allein die `MatchEngine`."
- **`DartResult<S>`:** Neues Feld `legEnded: Boolean = false` — durchgereicht aus `DartOutcome`.
- **`MatchEngine<S>`:**
  - Neue private Hilfsmethode `resolveLegScoreWinner(): Int` — ermittelt den Spieler mit
    dem höchsten `mode.legScore`, handhabt Gleichstand durch Konvention „kleinster Index
    gewinnt" (deterministisch dokumentiert).
  - Neue private Hilfsmethode `awardLeg(winnerIndex: Int): LegAward` — **für beide Sieg-Pfade**
    (legWon des Werfers UND legEnded via Rangvergleich) — hochzählen, Set/Match prüfen,
    `LegAward` zurückgeben. Eliminiert Code-Duplikat zwischen beiden Szenarien.
  - In `applyDart`: Zwei Leg-Ende-Szenarien:
    1. `dartResult.legWon == true` → `legWinnerId = throwerId`, `awardLeg(throwerIndex)`.
    2. `dartResult.legEnded == true` → `winnerIndex = resolveLegScoreWinner()`,
       `legWinnerId = playerIds[winnerIndex]`, `awardLeg(winnerIndex)`.
  - **`MatchDartResult.legWinnerId: Long? = null`** — Spieler-ID des Leg-Gewinners, gesetzt
    bei jedem Leg-Ende (beide Pfade). `null` = Leg läuft noch. **Neues Allgemein-Signal für
    UI/Persistenz:** `legWinnerId != null` ⟹ „Leg ist entschieden."
  - Aufschub-Modell (ADR-0027) bleibt unverändert, trägt für beide Sieg-Pfade.

**ViewModel-Seite (`ui/game/GameViewModel.kt`):**
- **Gewinner-Auflösung:** `val legWinnerId = result.legWinnerId; val winnerId = legWinnerId ?: throwerId`.
  `legWinnerId` hat Vorrang; bei `null` bleibt der Werfer „aktiver" Spieler.
- **LegWon-Panel-Bedingung:** Neue Logik: `if (legWinnerId != null) { ... LegWonContent ... }`.
  Beide Sieg-Pfade zeigen das gleiche Panel mit unterschiedlichem Gewinner-Namen.
- **Kontrollpause (ADR-0026):** Bei `legEnded` übersprungen — ein rundenbasiertes Leg-Ende
  bedeutet oft Aufnahme-Ende mitten in der Aufnahme; eine Pause dort wäre verwirrend.
- **Persistenz:** Beide Sieg-Pfade nutzen identische `finishLeg(winnerId)`/`finishLegAndMatch(winnerId)`.

**Test-Infrastruktur:**
- **Neue Test-Fixture `RoundLimitFakeMode`** (`testing/RoundLimitFakeMode.kt`):
  - Rundenbasierter Test-Modus (nie `legWon`, immer `legEnded`).
  - Dart-Kontingent pro Spieler (default 2, konfigurierbar).
  - `legScore` liefert Punktestand (oder Interface-Default `0` bei `reportLegScore=false`).
  - Beweis des erweiterten Vertrags: Gewinner ist regelmäßig NICHT der letzte Werfer.
  - Nicht im Produktionskatalog, nur für Tests.

**Test-Suiten:** 39 neue Tests (insgesamt 636 grün = 597 bestehende + 39 neu):
- `GameModeContractTest.kt` (+5 neue Tests): Vertrags-Validierung (legEnded XOR-Invariante,
  legScore-Rückgabewert) für alle Modi.
- `MatchEngineLegEndedTest.kt` (10 Tests, neu): Basis-Szenarien (rundenbasiertes Leg-Ende,
  Rangvergleich-Gewinner, Gleichstand, Set-/Match-Grenzen).
- `MatchEngineLegEndedHardeningTest.kt` (7 Tests, neu): Edge-Cases (Cross-Turn-Undo-Tiefe
  nach einem `legEnded`-Sieg, Set-/Match-Grenzen, argmax über 3+ Spieler, Degenerat-Fall
  `legScore=0` für alle).
- `LegEngineLegEndedTest.kt` (8 Tests, neu): Einzelspieler-Sicht der LegEngine auf `legEnded`
  (Sofort-Ende beim 1./2./3. Dart, permanente No-ops von `applyDart`/`startNewTurn`/
  `undoLastDart`).
- `GameViewModelLegEndedTest.kt` (5 Tests, neu): VM-Seite (LegWon-Panel-Bedingung, Gewinner-Name,
  Persistenz, Fachlichkeit).
- `GameViewModelLegEndedHardeningTest.kt` (4 Tests, neu): VM-Härtung (Kontrollpause-Übersprung,
  Modus-Agnostik).

**Regressionssicherheit:** Alle bestehenden Tests der Modi X01, Cricket, Around the Clock
bleiben grün. Keine Code-Änderungen in den Produktions-Modus-Implementierungen.

**Geänderte/neue Dateien:**
- **ADR-0028** (`docs/decisions/0028-leg-ende-ohne-werfer-sieg.md`): Zentrale Entscheidung
  (Kontext, Vertragserweiterung, Engine-/ViewModel-Änderungen, Test-Strategie, Konsequenzen).
- **docs/decisions/README.md:** Neue Zeile für ADR-0028.
- **docs/ROADMAP.md:** Shanghai-Zeile um ADR-0028-Link ergänzt.
- **game/DartOutcome.kt:** `legEnded: Boolean = false` + KDoc.
- **game/GameMode.kt:** `fun legScore(state: S): Int = 0` + ausführliche KDoc.
- **game/engine/DartResult.kt:** `legEnded: Boolean = false` + KDoc.
- **game/engine/LegEngine.kt:** `legEnded` flag, `isLegEnded` prop, `legClosed`, `applyDart`
  erweitert, `startNewTurn`/`undoLastDart` mit `legClosed`-Check, `LegEngineSnapshot` KDoc.
- **game/engine/MatchDartResult.kt:** `legWinnerId: Long? = null` + ausführliche KDoc.
- **game/engine/MatchEngine.kt:** `resolveLegScoreWinner()`, `awardLeg()`, beide `applyDart`-Pfade.
- **ui/game/GameViewModel.kt:** Gewinner-Auflösung, LegWon-Panel-Bedingung, Kontrollpause-Übersprung.
- **testing/RoundLimitFakeMode.kt** (neu): Test-Fixture als Vertrags-Beweis.
- **Test-Dateien:** GameModeContractTest (+5), MatchEngineLegEndedTest (10), 
  MatchEngineLegEndedHardeningTest (7), LegEngineLegEndedTest (8),
  GameViewModelLegEndedTest (5), GameViewModelLegEndedHardeningTest (4).

**Verweise:**
- [ADR-0028](decisions/0028-leg-ende-ohne-werfer-sieg.md) — Zentrale Entscheidung.
- [ADR-0013](decisions/0013-spielmodi-domaenenlogik.md) — `GameMode<S>` und Strategie (unverändert).
- [ADR-0021](decisions/0021-undo-cross-turn-replay.md) — Replay-Mechanik (unverändert).
- [ADR-0022](decisions/0022-modus-infrastruktur.md) — Modus-Katalog (diese Entscheidung baut darauf auf).
- [ADR-0026](decisions/0026-turn-review-kontrollpause.md) — Kontrollpause (wird bei legEnded übersprungen).
- [ADR-0027](decisions/0027-undo-im-gewonnen-zustand.md) — Undo im Gewonnen-Zustand (gelten für beide Sieg-Pfade).

### Phase 4 — Shanghai

**Shanghai als vierter Katalog-Modus: rundenbasiert mit Sudden Death, legWon-Sofortgewinn, legEnded-Rangvergleich.**

Shanghai ist der erste **konkrete Produktions-Nutzer** der in ADR-0028 etablierten `legEnded`/`legScore`-Infrastruktur.
Der Modus ändert das Spiel-Paradigma: Statt eines Werfer-Siegs (legWon) per direktem Checkout endet das Leg nach
7 regulären Runden (oder bei Sudden Death später) via Punktvergleich zwischen **allen Spielern** (legEnded), unabhängig
davon, wer gerade wirft.

**Regeln:**
- 7 reguläre Runden mit Zielzahlen 1–7. Pro Runde wirft jeder Spieler eine Aufnahme (3 Darts, kein Bust/Checkout).
- Nur Treffer auf die Zielzahl punkten: `target × multiplier` (Single/Double/Triple zählen alle).
- **Shanghai (S+D+T):** Wenn ein Spieler in einer Aufnahme Single, Double und Triple der Zielzahl trifft (Reihenfolge egal),
  gewinnt dieser Spieler das Leg sofort (`legWon = true`, Vorrang vor Rundenende). State-Vertrag: `visitHits` wird
  geleert, Zustand beschreibt bereits nächste Runde (für Undo/Replay-Konsistenz, ADR-0021).
- **Rundenende (legEnded):** Nach Runde ≥ 7, wenn Werfer der letzte der Runde ist (alle Gegner haben ≥ Runden)
  UND es einen **eindeutigen Punkte-Führenden** gibt (kein Gleichstand an der Spitze), meldet der Modus `legEnded = true`.
- **Sudden Death (Gleichstand):** Bei Gleichstand nach Runde 7+ geht das Spiel weiter (Runde 8 → Ziel 1, Runde 9 → Ziel 2, etc.)
  bis ein Spieler eindeutig führt.

**Zustandsvertrag:**
`ShanghaiState(dartsThrown: Int, points: Int, visitHits: Set<Int>)` — pure Domäne, Runde/Ziel abgeleitet.
Nach jeder vollen Aufnahme oder Shanghai-Sieg wird `visitHits = ∅` (leergeleert), Zustand zeigt nächste Runde.

**UI-Entscheidungen:**
- **Hero:** Akkumulierter `points` (nicht Zielzahl wie Cricket).
- **Runde/Ziel:** „Runde n / 7" (Runden 1–7); „Runde n" (Runden 8+, Stechen ohne „/ 7").
- **Stechen-Chip:** Visuell im Scoreboard-Kopf, sichtbar wenn **alle** Spieler in Runde > 7. Zentral gesteuert,
  nicht pro Spieler (zuverlässiger als dezentrale Markierungen).
- **Visit-Zellen:** S/D/T der laufenden Aufnahme immer sichtbar (kontrastiert via Invertierung, keine neuen Farben).
- **Zustand nach Shanghai-Sieg:** State zeigt bereits die nächste Runde (Undo/Replay-Konsistenz); die
  Kontrollpause wird übersprungen (ADR-0026 + ADR-0027), das LegWon-Panel rendert kein Board und zeigt
  diesen Zustand daher nicht — sichtbar wäre er nur auf der Spieler-Karte im Playing-Scoreboard.

**Code-Struktur:**
- `ShanghaiState` (pure Domäne, Value-Object mit `dartsThrown`, `points`, `visitHits`, abgeleitete Properties).
- `ShanghaiMode : GameMode<ShanghaiState>` (`key = "SHANGHAI"`, implementiert Regeln, `applyDart`, `legScore`).
- `ShanghaiUiAdapter : ModeUiAdapter<ShanghaiState>` (UI-Abstraktion).
- `GameModeCatalog` (4. Eintrag: `GameModeInfo(SHANGHAI, usesStartScore=false, usesDoubleOut=false)`).
- `PlayerBoardUi.Shanghai` (sealed subtype: `round`, `target`, `points`, `visitHits`, `ROUNDS=7`).
- `GameViewModel.provideFactory` (SHANGHAI-Branch).
- `MatchScoreboard.kt` erweitert: `ShanghaiBoard`, `ShanghaiPointsHero`, `ShanghaiVisitRow`, `ShanghaiVisitCell`,
  `shanghaiCardCd`, **Stechen-Chip im Kopf**.
- `strings.xml` (17 neue `game_shanghai_*`-Keys).

**Test-Verifikation:**
- **ShanghaiModeTest.kt** (19 Tests): Happy Path (Runden, Punkte, Shanghai, Rundenende R7 mit Gewinner).
- **ShanghaiModeEdgeCasesTest.kt** (18 Tests): Sudden Death, Shanghai-Reihenfolge, visitHits-Reset, Gleichstand,
  Undo-Konsistenz, Sieger-Karte-Verhalten.
- **ShanghaiMatchIntegrationTest.kt** (7 Tests): Engine-Verdrahtung über MatchEngine/LegEngine, Mehrspieler,
  Rotation und Undo (reines JUnit, kein Room).
- **ShanghaiUiAdapterTest.kt** (7 Tests): Adapter-Logik, round/target, visitHits-Mapping.
- **ShanghaiViewModelTurnReviewTest.kt** (2 Tests): Kontrollpause-Übersprung bei legEnded.
- **GameModeCatalogTest.kt** (+2 Tests, 8 → 10): Shanghai-Eintrag im Katalog.
- **GameModeInfrastructureTest.kt** (+2 Tests, 9 → 11): Shanghai-Branch in `provideFactory` / UI-Adapter.

**Testsuite gesamt:** **693 grün** (636 Bestand + 57 neue Shanghai-Tests über sieben Dateien).

**IST-Verhalten (dokumentiert):**
- Voreilende Gegner blockieren Rundenende nicht (>=-Vergleich bei completedRounds).
- Solo-Spiel endet trivial nach Runde 7 (keine Gegner, eindeutiger Führender = der Spieler selbst).
- Zustand zeigt nach Shanghai-Sieg bereits die nächste Runde (State-Vertrag); das LegWon-Panel
  rendert kein Board und zeigt diesen Zustand daher nicht.

**Verweise:**
- [ADR-0029](decisions/0029-shanghai-katalog-modus.md) — Zentrale Entscheidung (Shanghai-spezifisch).
- [ADR-0028](decisions/0028-leg-ende-ohne-werfer-sieg.md) — legEnded/legScore-Infrastruktur.
- [ADR-0022](decisions/0022-modus-infrastruktur.md) — Modus-Katalog-Architektur.
- [ADR-0026](decisions/0026-turn-review-kontrollpause.md) — Kontrollpause (übersprungen bei legEnded).
- [ADR-0027](decisions/0027-undo-im-gewonnen-zustand.md) — Undo im Gewonnen-Zustand (gelten für legWon + legEnded).

### Phase 4 — Count Up / High Score

**Count Up als fünfter Katalog-Modus: reiner Punktesammel-Modus ohne Zielzahlen, zweiter legEnded-Nutzer.**

Count Up ist der zweite **konkrete Produktions-Nutzer** der in ADR-0028 etablierten `legEnded`/`legScore`-Infrastruktur
und vereinfacht das Shanghai-Muster auf seine Essenz: ein rundenbasierter Modus ohne Zielzahlen, ohne Shanghai-Sieg,
ohne Trefferspur — alle Darts zählen ungefiltert.

**Regeln:**
- 8 reguläre Runden mit je einer Aufnahme (3 Darts, insgesamt 24 Darts). Kein Ziel, kein Bust, kein Checkout, kein Sofort-Sieg.
- **JEDER Dart zählt seinen eigenen Wert ungefiltert:** `dart.value` (Segment × Multiplier). Single/Double/Triple zaehlen voll,
  Bull 25, Doppel-Bull 50, Fehlwurf 0 — jeder Dart bleibt im Spiel.
- **Rundenende (legEnded):** Nach Runde ≥ 8, wenn Werfer der letzte der Runde ist (alle Gegner haben ≥ Runden)
  UND es einen **eindeutigen Punkte-Führenden** gibt (kein Gleichstand an der Spitze), meldet der Modus `legEnded = true`.
- **Sudden Death (Gleichstand):** Bei Gleichstand nach Runde 8+ geht das Spiel weiter (Runde 9, 10, … unbegrenzt)
  bis ein Spieler eindeutig führt.

**Zustandsvertrag:**
`CountUpState(dartsThrown: Int, points: Int)` — pure Domäne, Runde abgeleitet. Nach jeder vollen Aufnahme zeigt
der Zustand bereits die nächste Runde (kein `visitHits` wie Shanghai).

**UI-Entscheidungen:**
- **Hero:** Akkumulierter `points` (wie Shanghai), große Zahl — aber auf schmalen Karten (< 120 dp) wechselt die
  Typo-Größe `displaySmall` auf eine kleinere Stufe, um 4-stellige Stände ohne Ellipse anzuzeigen.
- **Runde/Fortschritt:** „Runde n / 8" (Runden 1–8); „Runde n" (Runden 9+, Stechen ohne „/ 8").
  Im schmalen Portrait wechselt auf „R n/8" (Kurzform).
- **Stechen-Chip:** Visuell im Scoreboard-Kopf, sichtbar wenn **alle** Spieler in Runde > 8. Zentral gesteuert,
  identisch zu Shanghai (ADR-0029).
- **Keine Zellen:** Count Up zeigt keine S/D/T-Trefferzellen; Hero und Runde reichen aus.

**Generalisierungen (Refactoring in diesem PR):**
- **`ShanghaiPointsHero` → `PointsHero(points, label, style)`:** Generisch für beide Modi, Aufrufer bestimmt Größe.
  - Shanghai: `label = stringResource(R.string.game_shanghai_points_label)`, `style = displaySmall` (unverändert).
  - Count Up: `label = stringResource(R.string.game_countup_points_label)`, `style = displaySmall` oder kleiner
    bei Kartenbreite < 120 dp.
  - **Nebeneffekt:** Der `softWrap=false` in der generalisierten `PointsHero.Text()` gilt jetzt für beide Modi
    (Shanghai trägt ein minimales visuelles Delta — durch Analyse als No-op eingestuft, keine
    Umbruchstelle bei maxLines=1; nicht durch UI-Tests abgedeckt, da es im Repo keine Compose-UI-Tests gibt).
- **`isShanghaiSuddenDeath(...)` → `isSuddenDeath(...)` + `isOvertime(board): Boolean?`:** Generisch für beide Modi.
  - `isOvertime` ist dreiwertig: `true`/`false` für rundenbasierte Modi (Shanghai/Count Up, je nachdem
    ob `round > ROUNDS`), `null` sonst (X01, Cricket, ATC).
  - `isSuddenDeath` konsultiert `isOvertime` für alle Spieler; Stechen-Chip nur wenn alle true melden.
  - **Konsequenz:** Ein künftiger rundenbasierter Modus ergänzt genau einen Zweig in `isOvertime`;
    `isSuddenDeath` bleibt unverändert.
- **`SHANGHAI_ROUND_TARGET_COMPACT_BREAKPOINT` → `ROUND_LINE_COMPACT_BREAKPOINT`:** Der
  Kartenbreiten-Schwellenwert (120 dp) für die Kurzform der Rundenzeile ist jetzt generisch benannt,
  da Shanghai und Count Up ihn gemeinsam nutzen.

**Code-Struktur:**
- `CountUpState` (pure Domäne, Value-Object mit `dartsThrown`, `points`, abgeleitete Properties).
- `CountUpMode : GameMode<CountUpState>` (`key = "COUNT_UP"`, implementiert Regeln, `applyDart`, `legScore`).
- `CountUpUiAdapter : ModeUiAdapter<CountUpState>` (UI-Abstraktion).
- `GameModeCatalog` (5. Eintrag: `GameModeInfo(COUNT_UP, usesStartScore=false, usesDoubleOut=false)`).
- `PlayerBoardUi.CountUp` (sealed subtype: `round`, `points`, `ROUNDS=8`).
- `GameViewModel.provideFactory` (COUNT_UP-Branch).
- `MatchScoreboard.kt` erweitert: `CountUpBoard`, generalisierte `PointsHero`, generalisierte `isSuddenDeath`+`isOvertime`.
- `strings.xml` (9 neue `game_countup_*`-Keys: points_label, round, round_extra, round_short, round_extra_short,
  player_card_cd, current_player_cd, round_cd, round_extra_cd; 2 generalisierte `game_sudden_death*`-Keys).

**Test-Verifikation:**
- **CountUpModeTest.kt** (15 Tests): Happy Path (Runden, Punkte, legEnded nach R8, Gleichstand-Behavior, Sudden Death).
- **CountUpModeEdgeCasesTest.kt** (8 Tests): gemischte Wurfarten in einer Aufnahme, 180er-Aufnahme ohne
  legWon, handgerechnete Akkumulation über 8 unterschiedliche Runden, Gleichstand-Kette über zwei
  Verlängerungsrunden, 3-Spieler-Szenario mit einem Führenden ungleich dem Werfer, Gleichstand nur
  unter nicht-führenden Gegnern, riesiger Vorsprung vor Runde 8 ohne legEnded, Flag-Invariante
  (`bust`/`legWon`) über 15 Runden.
- **CountUpMatchIntegrationTest.kt** (6 Tests): Engine-Verdrahtung über MatchEngine/LegEngine, Mehrspieler,
  Rotation (reines JUnit, kein Room).
- **CountUpUiAdapterTest.kt** (5 Tests): Adapter-Logik, round-Berechnung, Kartensynthese.
- **CountUpViewModelTurnReviewTest.kt** (2 Tests): Kontrollpause-Übersprung bei legEnded (identisch Shanghai).
- **GameModeCatalogTest.kt** (+2 Tests): Count-Up-Eintrag im Katalog.
- **GameModeInfrastructureTest.kt** (+2 Tests): Count-Up-Branch in `provideFactory` / UI-Adapter.

**Testsuite gesamt:** **733 grün** (693 Bestand + 40 neue Count-Up-Tests über fünf neue plus zwei
erweiterte Dateien).

**IST-Verhalten (dokumentiert):**
- Voreilende Gegner blockieren Rundenende nicht (>=-Vergleich, identisch Shanghai).
- Solo-Spiel endet trivial nach Runde 8 (keine Gegner, eindeutiger Führender = der Spieler selbst).
  Diese Konstellation ist über die MatchEngine nicht erreichbar (Match ≥ 2 Spieler).
- Zustand zeigt nach legEnded bereits die nächste Runde (State-Vertrag); das LegWon-Panel
  rendert kein Board und zeigt diesen Zustand daher nicht.
- **LastTurnLine-Besonderheit:** Die rohe Dart-Summe ist bei Count Up ausnahmsweise exakt die gewertete
  Aufnahme-Summe (jeder Dart zählt), anders als Cricket/ATC (die ein Scoring-Ziel berücksichtigen).

**Backlog-Folge:**
Mit 5 Modi im Katalog wird das Setup-Screen-Layout enger: Die Modus-Auswahl (`ModeSection`) bricht
mehrzeilig um bei 360 dp Breite. Das Backlog-Item „lokalisierte Modus-Labels + umbruchfähige Modus-Auswahl"
wird **DRINGENDER** — Modus-Labels im Setup sind nicht mehr optional, sondern stark empfohlen
(siehe [ADR-0030 Konsequenzen](decisions/0030-count-up-katalog-modus.md#konsequenzen)).

**Verweise:**
- [ADR-0030](decisions/0030-count-up-katalog-modus.md) — Zentrale Entscheidung (Count-Up-spezifisch + Generalisierungen).
- [ADR-0028](decisions/0028-leg-ende-ohne-werfer-sieg.md) — legEnded/legScore-Infrastruktur.
- [ADR-0029](decisions/0029-shanghai-katalog-modus.md) — Shanghai als Vorgänger und Muster-Vorbild.
- [ADR-0022](decisions/0022-modus-infrastruktur.md) — Modus-Katalog-Architektur.
- [ADR-0026](decisions/0026-turn-review-kontrollpause.md) — Kontrollpause (übersprungen bei legEnded).
- [ADR-0027](decisions/0027-undo-im-gewonnen-zustand.md) — Undo im Gewonnen-Zustand (gelten für legEnded).

### Phase 4 — Killer-Modus: PR A (Infrastruktur) — Spieler-Identität, Eliminierung, Gegner-Sicht

**Killer** (Phase 4, letzter Klassiker) braucht drei additive Vertragserweiterungen der Modus-Infrastruktur
(ADR-0022), die fünf bisherige Modi nicht benötigen: (1) **Spieler-Identität** (`GameMode.initialState(config, playerIndex)`)
für per-Spieler-Zielzahlen (deterministisch ableitbar, nicht gewürfelt in initialState — Zufall vorab in
GameConfig eingefroren); (2) **Eliminierung** (`GameMode.isEliminated(state, opponents)` + Skip-Rotation
`MatchEngine.nextActiveIndex` nur im turnEnded-Zweig, nicht in Sieg-Pfaden); (3) **Gegner-abhängige Anzeige**
(`ModeUiAdapter.board(state, opponents)`), um Gegner-Effekte (hier neu eingeführter Inversions-Trick, siehe
Verweise) im UI korrekt abzuleiten.

**Architektur-Punkte:**
- **Additive Verträge:** Alle drei Erweiterungen sind Overloads/Defaults — keinen bestehenden Modus anfassen,
  733 Bestandstests laufen unverändert grün.
- **Eine Stelle für playerIndex-Durchreichung:** `MatchEngine.createLegEngine(playerIndex)` ist der Single Point
  of Truth über alle drei Erzeugungspfade (Init, Undo-Replay, Leg-Wechsel) — stabilisiert Spieler-Identität
  über Undo und Leg-Grenzen.
- **Skip-Semantik gezielt:** Im `turnEnded`-Zweig der Rotation eliminierte Spieler überspringen (live aus
  `legEngines` gelesen wie applyDart-Gegner). Nicht in Sieg-Pfaden (`deferLegTransition`) — frische Engines
  haben alle Spieler aktiv, Skip wäre wirkungslos und würde auf veralteten Zustaenden des beendeten Legs rechnen.
- **Determinismus bewahrt:** Reine Funktionen (kein Zufall in initialState, isEliminated nur Ableitung aus
  Zustaenden), Gegner-Listen nur lesend — Undo-Replay garantiert identische Ergebnisse.

**Verworfene Alternativen:**
- applyDart-Fremdmutation (Seiteneffekte auf Gegner): Bricht Read-only-Vertrag + Replay-Determinismus.
- opponentEffects im DartOutcome: Gleiche Risiken + Zusatzschicht.
- No-Op-Würfe für Eliminierte: DB-Verschmutzung wie Shanghai-Phantom-Dart.
→ **Gewählte Lösung:** Inversions-Trick (hier neu eingeführtes Muster, baut auf dem Gegner-Lesezugriff
  aus ADR-0022 auf) — jeder trackt nur **eigene** Treffer; Gegner-Leben werden **rein abgeleitet**
  (Determinismus-Anforderung nach ADR-0021).

**Test-Verifikation:**
Alle Tests nutzen den geteilten [`EliminationFakeMode`](../app/src/test/java/com/mechanicel/tomsdarts/testing/EliminationFakeMode.kt)
(Test-Fixture, kein Produktions-Modus): Er implementiert zwei der drei Vertragserweiterungen —
`initialState(config, playerIndex)` und `isEliminated` — und leitet die Leben eines Spielers rein aus den
Treffern der Gegner ab (Inversions-Trick). Die dritte Erweiterung (`board(state, opponents)`) implementiert
kein GameMode, sondern je Test lokal ein `ModeUiAdapter`-Adapter (`EliminationUiAdapter` in den
ViewModel-Tests), der die abgeleiteten Leben aufs bestehende `PlayerBoardUi.X01`-Board abbildet.

- **MatchEngineEliminationTest.kt** (14 Tests): Spieler-Identität über den Sitzplatz-Index, Rotation ohne
  Eliminierung bleibt Bestandsverhalten, Skip einzelner/mehrerer eliminierter Spieler (auch über die
  Listengrenze hinweg), Leg-Sieg sobald alle Gegner eliminiert sind, Undo-Replay über einen Skip hinweg
  (inkl. Rundreise) und der Spieler-Identität, Leg-Wechsel behält die Identität, Iterationsdeckel
  `playerCount` (entartete „alle eliminiert"-Rotation fällt defensiv auf `nextIndex` zurück), sowie —
  neu — der Zweig, in dem der Werfer als einziger Aktiver übrig bleibt und seine Aufnahme erneut wirft.
- **MatchEngineEliminationHardeningTest.kt** (7 Tests): Skip x mehrfache Undo-Ketten (Rundreise über mehrere
  Aufnahmen), Undo mitten in einer Skip-Sequenz (Eliminierung bleibt erhalten), Skip x Sieg-Pfade (Leg-Commit
  und Undo eines eliminierungsbehafteten Sieges), Mehrfach-Eliminierung über mehrere Aufnahmen hinweg,
  playerIndex-Stabilität bei fünf Spielern über Undo und Leg-Wechsel, Eliminierung auf dem letzten Dart der
  Aufnahme wirkt sofort auf die Rotation.
- **GameViewModelOpponentBoardTest.kt** (3 Tests): Zu Leg-Beginn zeigt jede Karte die vollen abgeleiteten
  Leben, ein Treffer senkt gezielt die Karte des getroffenen Gegners, ein zweiter Treffer + Undo stellen die
  Anzeige korrekt wieder her.
- **GameViewModelEliminationTest.kt** (3 Tests): Skip x Kontrollpause (Turn-Review zeigt den übersprungenen
  Folgespieler korrekt), Skip x Sieg-Pfad über `onNewLeg` (neues Leg startet mit allen Spielern wieder aktiv),
  `onUndoWin` nach eliminierungsbehaftetem Sieg stellt Eliminierung und Werfer korrekt wieder her.
- **ModeUiAdapterOpponentBoardRegressionTest.kt** (6 Tests): Alle fünf Bestandsadapter (X01, Cricket, Around
  the Clock, Shanghai, Count Up) akzeptieren die neue `board(state, opponents)`-Signatur unverändert (nutzen
  den Default, ignorieren opponents) + Sanity-Check, dass die verglichenen Boards nicht trivial gleich sind.
- **GameModeContractTest.kt** (+6 Tests): `initialState(config, playerIndex)` delegiert per Default auf die
  indexlose Variante (Modus ohne Identität) und liefert bei allen Bestandsmodi dasselbe Ergebnis wie die
  einstellige Variante, `isEliminated`-Default ist `false`, sowie drei Tests speziell für
  `EliminationFakeMode` (Zielzahl aus dem Sitzplatz, Leben aus Gegner-Treffern abgeleitet, Leg-Sieg erst wenn
  alle Gegner eliminiert sind).

**Testsuite gesamt:** **772 grün** (733 Bestand + 39 neue Killer-Infrastruktur-Tests). Lint grün.

**PR A — Infrastruktur (diese PR):**
- `GameMode.initialState(config, playerIndex): S`-Overload mit Default.
- `GameMode.isEliminated(state, opponents): Boolean`-Methode mit Default `false`.
- `LegEngine(playerIndex: Int = 0)` erweitert.
- `MatchEngine.createLegEngine` reicht playerIndex durch (eine Stelle).
- `MatchEngine.nextActiveIndex(fromIndex)`: Skip-Schleife mit playerCount-Deckel, Fallback nextIndex.
- `MatchEngine.isEliminated(index)`: Hilfsmethode (LIVE aus legEngines).
- `ModeUiAdapter.board(state, opponents): PlayerBoardUi`-Overload mit Default.
- `GameViewModel.buildPlayers` berechnet und reicht opponents-Snapshot durch.
- Test-Fixture `EliminationFakeMode` + 39 neue Tests (s. o.).

**PR B — Killer v1-Produkt (Phase 4, später; noch nicht umgesetzt):**
- `KillerState` / `KillerMode` mit Inversions-Trick-Logik.
- v1-Zuschnitt: Zufalls-Zahlen via GameConfig-Seed (Match-konstant), 3 Leben pro Spieler, ab 2 Spielern
  spielbar (übliches Minimum der App, fachlich ab 3 Spielern interessanter), `scored=0` für jeden
  Killer-Dart (Killer kennt keine Punktwertung), **kein** Selbst-Treffer (würde eine vierte
  Vertragserweiterung `legScore(state, opponents)` brauchen — bewusst vermieden, um PR B atomar zu halten).
- Killer-Eintrag im `GameModeCatalog`.

**Bewusst zurückgestellt (BACKLOG):**
- **Setup-Zahlwahl pro Teilnehmer:** Spieler wählen die 5 Zielzahlen vor dem Leg statt Seed.
- **Konfigurierbare Leben:** `gameConfig.killerLives` statt hartcodiert 3.
- **Selbst-Treffer-Variante:** Würde `legScore(state, opponents)` erfordern (Score-Ranking statt Leben).

**Verweise:**
- [ADR-0031](decisions/0031-modus-infrastruktur-killer-spieler-identitaet-eliminierung-gegner-sicht.md) — Zentrale Entscheidung (Spieler-Identität, Eliminierung, Gegner-Sicht).
- [ADR-0013](decisions/0013-spielmodi-domaenenlogik.md) — Strategie-Interface GameMode<S>.
- [ADR-0021](decisions/0021-undo-cross-turn-replay.md) — Replay-Determinismus (Grund, warum die Ableitung des Inversions-Tricks rein sein muss).
- [ADR-0022](decisions/0022-modus-infrastruktur.md) — Gegner-Lesezugriff, Katalog, UI-Abstraktion.
- [ADR-0026](decisions/0026-turn-review-kontrollpause.md) — Kontrollpause (profitiert von Skip automatisch).
- [ADR-0027](decisions/0027-undo-im-gewonnen-zustand.md) — Undo im Gewonnen-Zustand (v1-Killer nicht betroffen).

### Phase 4 — Killer als sechster Katalog-Modus (PR B: KillerMode + Katalog-Integration)

**Killer** ist der letzte Klassiker-Modus und **erste produktive Nutzer der Infrastruktur aus PR A (ADR-0031)**.
v1-Zuschnitt: Zahlen 1–20 eindeutig per Seed, 3 Leben pro Spieler (hartcodiert), Zwei-Phasen-Spielablauf
(Killer-Werdung → Lebensabzug), Eliminierung überspringt die Rotation.

**Regeln v1:**
- **Spieler-Zielzahlen:** Deterministisch aus `GameConfig.killerSeed` via `(1..20).shuffled(Random(seed))[playerIndex]`.
  Seed wird **einmalig in `provideFactory` eingefroren** (privater Extension `withKillerSeed`) — bei Undo-Replay/Leg-Wechsel
  stabil (Determinismus-Vertrag ADR-0021). **Seed wird nicht persistiert** (→ BACKLOG).
- **Phase 1 — Killer-Werdung:** Werfer wirft auf sein Double (Zielzahl) → Status wird „Killer", `scored=1`.
- **Phase 2 — Lebensabzug:** Werfer wirft auf Doubles lebender Gegner → deren `hitsOn` erhöht sich, `scored=1`.
  Treffer auf Eliminierte wirkungslos.
- **Leben:** Abgeleitet via **Inversions-Trick** als `3 − Σ(gegnerische Treffer)`. **Eine Formel-Quelle**
  `KillerState.livesOf(number, opponents)` überall konsistent genutzt (keine Redundanz).
- **Sieg:** Spieler mit dem letzten aktiven Leben bleibt übrig → `legWon` beim Werfer.
- **Keine Bust/Leg-Beendigung:** Killer hat kein Bust-Konzept; Leg endet nur durch Eliminierung aller Gegner.

**`scored`-Präzisierung gegenüber ADR-0031:**
Das Entwurfs-ADR sagte pauschal „`scored=0` für jeden Killer-Dart"; umgesetzt ist **`scored=1` je wirksam**
(Killer-Werdung / Lebensabzug), analog zu ATC, Shanghai, Count Up (Katalog-Konsistenz). Die Kontrollpause
zeigt damit sinnvolle Summen — Killer-Aktionen sind auf einen Blick erkennbar. **ADR-0031 um Update-Hinweis erweitert.**

**UI-Umsetzung:**
- **Spieler-Karte:** `PlayerBoardUi.Killer(number, isKiller, lives, maxLives=3)` + `eliminated`-Property.
- **Killer-Adapter (einziger, der Gegner-Snapshot nutzt):** `KillerUiAdapter` implementiert `board(state, opponents)`.
- **Mehrspieler-Scoreboard:** `KillerBoard` (Anzeige der Zielzahl), `KillerStatusLine` („Killer"/„Ausgeschieden"/„–"),
  `KillerLivesRow` + `KillerLifeCell` (Canvas-Punkte, Verlust „von rechts", 0.38f-Dimming für Eliminierte).
  `killerCardCd` für Accessibility.
- **LiveRegion-Erweiterung:** `PlayerScoreCard` zeigt jetzt auch die Killer-Info via TalkBack
  (Bedingung: `isCurrent || board is Killer`, weil Killer der einzige Modus mit **Fremdwirkung** ist).
- **11 neue Strings** (`game_killer_*`-Block); **6 Previews** für UI-Komponenten.

**Datei-Struktur:**
- `game/KillerState.kt` — Zustand (number, isKiller, hitsOn).
- `game/KillerMode.kt` — Regeln (initialState mit playerIndex, applyDart, isEliminated).
- `GameConfig.killerSeed: Long` (Default 0L; Provider friert es ein).
- `PlayerBoardUi.Killer` — UI-Darstellung.
- `KillerUiAdapter` — UI-Adapter (einziger mit `board(opponents)`), implementiert in `ModeUiAdapter.kt`
  (kein eigenes File — analog zu den übrigen Modus-Adaptern).
- `MatchScoreboard.kt` erweitert (KillerBoard, KillerStatusLine, KillerLivesRow, Killer-Komponenten).
- `GameModeCatalog` — 6. Eintrag.
- `GameViewModel.provideFactory` — KILLER-Branch.
- `strings.xml` — 11 neue Keys.

**Test-Verifikation:**
- **Implementer (25 Tests, 4 Dateien):**
  - `KillerModeTest.kt` (14): numberFor Determinismus, isKiller-Werdung, Lebensabzug, Eliminierung,
    `scored=1` je wirksamem Dart, legWon-Erkennung.
  - `KillerUiAdapterTest.kt` (6): board-Rendering, Gegner-Snapshot-Nutzung, lives-Ableitung.
  - `GameModeCatalogTest.kt` (+2): KILLER-Eintrag, korrekte Flags (startScore/doubleOut).
  - `GameModeInfrastructureTest.kt` (+3): provideFactory KILLER-Branch, UI-Adapter.
- **Tester (25 Tests, 4 Dateien):**
  - `KillerMatchIntegrationTest.kt` (5): Engine-Verdrahtung über MatchEngine/LegEngine, Mehrspieler, Rotation.
  - `KillerMatchUndoHardeningTest.kt` (5): Undo über Eliminierung, Replay-Stabilität, Sieg-Undo mit Killerschaft.
  - `KillerModeEdgeCasesTest.kt` (9): `numberFor` ausserhalb 0..19 (4), `livesOf`-Kappung (3),
    indexloser `initialState`-Fallback (2). (Selbst-Treffer-Wirkungslosigkeit ist in `KillerModeTest.kt`.)
  - `KillerViewModelTest.kt` (6): ViewModel-Verdrahtung, UI-State-Übergänge, Kontrollpause-Verhalten.

**Testsuite gesamt:** **822 grün** (772 Bestand + 50 neue Killer-Tests über vier neue plus zwei erweiterte Dateien).
Lint grün (1 neue `PluralsCandidate`-Info, folgt Hausmuster).

**IST-Verhalten (dokumentiert, nicht gefixt):**
- **Zyklische Zahlen-Kollision ab 20 Teilnehmern:** `playerIndex ≥ 20` → `playerIndex.mod(20)` (z.B. Index 20
  kollidiert mit Sitzplatz 0, Index 21 mit Sitzplatz 1 — welche Zahl das konkret ist, hängt vom Seed ab).
  Dokumentiert statt Crash; die App hat keinen Teilnehmer-Cap (nur `MIN_MATCH_PLAYERS=2` als Untergrenze) —
  20+ Teilnehmer sind praktisch unwahrscheinlich, aber nicht technisch verhindert.
  → BACKLOG: Entweder Teilnehmer-Cap oder Setup-Hinweis.
- **Seed nicht persistiert:** Künftiges Match-Resume braucht Seed-Persistierung in der `Match`-Entity.
  → BACKLOG: Entity-Update.

**Phase 4 damit vollständig:**
Alle Katalog-Modi (X01, Cricket, ATC, Shanghai, Count Up, Killer) sind implementiert; ein 7. Modus liegt
nicht vor. Die Infrastruktur hat ihre volle Tiefe bewiesen (drei neue Erweiterungen aus ADR-0031).

**Konsequenzen für Setup-Screen:**
Mit 6 Modus-Karten wird das Layout enger. Das bestehende BACKLOG-Item „lokalisierte Modus-Labels + umbruchfähige
Setup-UI" wird dringlicher — siehe [ADR-0032 Konsequenzen](decisions/0032-killer-sechster-katalog-modus.md#konsequenzen).

**Backlog-Ergänzungen:**
- **`killerSeed`-Persistenz:** Für Match-Resume.
- **Teilnehmer-Cap / >20-Warnung:** Zyklische Zahlen-Kollision handhaben.
- **LastTurnLine erweitert um Killer:** Die rohe Dart-Summe ist bei Killer wie bei Cricket/ATC
  (nicht zwingend gleich der gewerteten Summe — Treffer auf Eliminierte wirkungslos).
- **Setup-Label-Schärfung:** Lokalisierte Modus-Labels statt des rohen `mode.key` + umbruchfähiges Layout,
  jetzt dringlicher mit 6 Modi (siehe [ADR-0032 Konsequenzen](decisions/0032-killer-sechster-katalog-modus.md#konsequenzen)).

**Verweise:**
- [ADR-0032](decisions/0032-killer-sechster-katalog-modus.md) — Zentrale Entscheidung für Killer v1 (Regeln, Seed, UI, scored-Präzisierung).
- [ADR-0031](decisions/0031-modus-infrastruktur-killer-spieler-identitaet-eliminierung-gegner-sicht.md) — Infrastruktur-Basis (playerIndex-Vertrag, Eliminierung, Gegner-Sicht).
- [ADR-0021](decisions/0021-undo-cross-turn-replay.md) — Replay-Determinismus (Seed-Einfrierung erforderlich).
- [ADR-0022](decisions/0022-modus-infrastruktur.md) — Katalog-Architektur, Gegner-Lesezugriff.
- [ADR-0026](decisions/0026-turn-review-kontrollpause.md) — Kontrollpause (profitiert vom Skip).
- [ADR-0027](decisions/0027-undo-im-gewonnen-zustand.md) — Undo im Gewonnen-Zustand (Sieg-Undo mit Killerschaft getestet).

### Setup — Lokalisierte Modus-Labels + umbruchfähige Modus-Auswahl

Erledigt den BACKLOG-Eintrag „Lokalisierte Modus-Labels + umbruchfähige Modus-Auswahl im Setup"
(dringlich seit sechs Katalog-Modi, siehe ADR-0029/0030/0032).

**Umsetzung:**
- **Lokalisierte Namen:** Sechs `mode_label_*`-Strings (X01, Cricket, Around the Clock, Shanghai, Count Up,
  Killer); `gameModeLabelResIdOrNull(key)` bildet Kennung → Ressource ab, Fallback bei unbekannter Kennung
  ist die rohe Kennung (nie leerer Text). Karte und TalkBack-Ansage nennen den lokalisierten Namen.
- **Raster statt Row:** `ModeSection` stückelt die Modi in Reihen (`chunked(columns)`): 2 Spalten,
  ab 480 dp nutzbarer Breite 3 (`modeGridColumns`, via `BoxWithConstraints`). Unvollständige letzte Reihe
  wird mit `Spacer`-Platzhaltern aufgefüllt (Karten bleiben gleich breit); Karten einer Reihe sind gleich
  hoch (`IntrinsicSize.Min` + `fillMaxHeight`). Bewusst kein `FlowRow` (letzte Reihe würde aufgebläht,
  gleiche Reihenhöhe nur mit `ExperimentalLayoutApi`).
- **Karteninhalt:** `titleMedium`, bis 3 Zeilen (Ellipsis), Mindesthöhe 64 dp, seitliches Innenpolster.
- **Markierte Karte = aufgelöster Modus:** `resolveSelectedMode(key)` (Fallback erster Katalog-Eintrag)
  steuert Sections und Auswahl-Optik gemeinsam — bei unbekannter Kennung ist jetzt auch die X01-Karte
  markiert statt keiner.
- **4 neue Previews:** Around the Clock @360 dp, Shanghai mit fontScale 2.0, Modus-Auswahl @320 dp, Querformat.

**Tests:** `GameModeLabelResourcesTest` (Robolectric, 4: Wächter „jeder Katalog-Modus hat ein Label",
nicht leer/kein roher Key, Eindeutigkeit, unbekannt → null) und `ModeSelectionLayoutTest` (JVM, 7:
Spaltenzahl inkl. Grenzwert 480 dp, Auflösung bekannter Kennungen, Fallback bei unbekannter/leerer/
falsch geschriebener Kennung = Standardmodus). **Testsuite gesamt: 833 grün** (822 + 11). Lint grün
(keine neuen Warnungen).

**Verweise:**
- [ADR-0033](decisions/0033-modus-auswahl-raster-setup.md) — Raster mit 2/3 Spalten, Breakpoint 480 dp, Alternativen.

### Phase 5 — Auswertungs-Queries auf throw-level-Daten (Analytics-Datenzugriff)

Datenzugriffs-Fundament für alle Analytics-Folgeaufgaben (Kennzahlen, Sequenzen, Screens) —
**noch keine Kennzahlen, keine UI**. Architektur in [ADR-0034](decisions/0034-analytics-datenzugriff.md).

**Was:**
- **`data/dao/StatsDao.kt`** (rein lesend): eine flache Join-Query `turns` ⋈ `legs` ⋈ `matches`,
  `throws` per LEFT JOIN, als `StatsThrowRow` (eine Zeile je Wurf; `data/dao/StatsRows.kt`).
  Varianten: `getThrowRowsForPlayer(playerId, modeType: String? = null)` (nur eigene Aufnahmen,
  optionaler Modus-Filter), `getThrowRowsForMatch(matchId)` (alle Spieler) sowie
  `getMatchesForPlayer(playerId)` (`StatsMatchRow`, über `match_players`, neueste zuerst).
  Sortierung: Match chronologisch → Set → Leg → `turnIndex` → `dartIndex`.
  In `TomsDartsDatabase.statsDao()` registriert. **Keine Schemaänderung, DB bleibt v2.**
- **Neues Paket `analytics/`** (pur Kotlin, kein Android): `AnalyticsLeg`, `AnalyticsVisit`,
  `AnalyticsDart`, `AnalyticsMatchSummary` + pure Mapping-Funktionen
  `List<StatsThrowRow>.toAnalyticsLegs()` / `StatsMatchRow.toMatchSummary()` mit stabilem
  Reihenfolge-Vertrag.
- **`data/repository/StatsRepository.kt`** (dünn, ADR-0011): `legsForPlayer(playerId, modeType = null)`,
  `legsForMatch(matchId)`, `matchesForPlayer(playerId)`; als `AppContainer.statsRepository` bereitgestellt.

**Warum:** Eine Abfrage statt N+1 über die CRUD-DAOs; Gruppierung und künftige Kennzahlen
bleiben pure, JVM-testbare Funktionen. Zwei Folgeaufgaben (Kennzahlen, Sequenzen) bauen
parallel auf dem stabilen Domänenmodell auf.

**Verhalten (dokumentiert):**
- Bust-Aufnahmen sind mit allen real geworfenen Darts enthalten (`bust = true`).
- Aufnahme ohne persistierte Würfe → Visit mit leerer Dart-Liste (LEFT JOIN).
- Aufnahmen gelöschter Spieler (`playerId = null`) fallen aus der Spieler-Query, bleiben
  in der Match-Query erhalten.
- Unbeendete Matches/Legs sind enthalten (`finished = false`); Kennzahlen filtern selbst.

**Tests:** `StatsDaoTest` (12: Join-Felder, Spieler-/modeType-Filter, Sortierung über
Matches/Sets/Legs, Bust, Turn ohne Würfe, gelöschter Spieler, Match-Query, Match-Liste
distinct/absteigend), `AnalyticsMappingTest` (11, pur JVM), `StatsRepositoryTest` (4),
`AppContainerTest` erweitert. Gesamt **860 grün**, Lint grün.

**Index-Notiz:** mögliche spätere Indizes (`turns(playerId, legId)`, `matches(modeType)`,
`matches(startedAt)`) nur im ADR vermerkt — bräuchten Migration v2 → v3.

### Phase 5 — Kennzahlen: 3-Dart-Average, First-9-Average, Checkout-Quote, Trefferverteilung

Erste Analytics-Kennzahlen als **pure Funktionen** auf dem Domänenmodell aus ADR-0034 —
**keine UI, kein ViewModel, keine DAO-/Schemaänderung**. Definitionen in
[ADR-0035](decisions/0035-analytics-kennzahlen-definitionen.md).

**Was:**
- **`analytics/X01Metrics.kt`:** `computeX01Metrics(legs, playerId): X01Metrics` mit
  `dartsThrown`, `pointsScored`, `threeDartAverage`, `firstNineAverage`, `checkoutAttempts`,
  `checkoutHits`, `checkoutRate`, `highestCheckout`, `legsPlayed`, `legsWon`; dazu
  `isOneDartCheckout(remaining, doubleOut)` (nutzt mit Double-Out die 1-Dart-Routen von
  `checkoutSuggestion` aus `game/Checkout.kt`). Nur Legs mit `modeType == GameModeCatalog.X01`.
- **`analytics/HitDistribution.kt`:** `computeHitDistribution(legs, playerId): HitDistribution`
  über alle Modi — Zählung je Feld (`HitField(segment, multiplier)`, inkl. Miss und Bull), je
  Segment, je Multiplier (ohne Misses) plus `misses` und Anteile Single/Double/Triple/Miss.

**Warum:** Kern-Kennzahlen aus ADR-0005; als pure Funktionen JVM-testbar und sowohl für die
Spieler- (`legsForPlayer`) als auch die Match-Ansicht (`legsForMatch`, Filter per `playerId`)
nutzbar.

**Verhalten / Produktentscheidungen:**
- **Bust-Darts zählen als geworfene Darts mit 0 Punkten** (PDC-/DartConnect-Konvention) —
  schließt die BACKLOG-Frage „`dartsUsed` schließt Bust-Darts ein".
- Gewinnende Aufnahme zählt mit ihrer tatsächlichen Dart-Zahl; Aufnahmen ohne Darts werden
  übersprungen. First-9 = erste bis zu 3 eigene Aufnahmen je Leg (nach `turnIndex`).
- **Checkout-Quote dartbasiert:** Rest-Replay ab `startScore` (Bust setzt zurück); Versuch =
  Dart bei 1-Dart-beendbarem Rest (Double-Out: gerade 2..40 oder 50; sonst jeder mit einem
  Treffer erreichbare Wert), Erfolg = Dart auf 0 in einem vom Spieler gewonnenen Leg.
  Höchster Checkout = Rest vor der gewinnenden Aufnahme.
- Unbeendete Legs zählen für Averages und Checkout-Versuche, nicht für `legsPlayed` und
  Checkout-Erfolge. Leere Eingabe → `null` statt Division durch 0.

**Tests:** `X01MetricsTest` (18, handgerechnete Szenarien: 501-Leg, Bust, Gewinn mit 1/2/3
Darts, Double-Out vs. ohne, Versuche über mehrere Aufnahmen, Bull-Finish, Nicht-X01 ignoriert,
Match-Ansicht mit mehreren Spielern, leere Eingabe, unbeendetes Leg, First-9-Reihenfolge),
`HitDistributionTest` (4), gemeinsame Builder in `AnalyticsTestData.kt`. Gesamt **882 grün**,
Lint grün.

**Umsetzungsnotiz:** Der Erfolg wird zusätzlich gegen `winnerId == playerId` und
`finished` geprüft, damit inkonsistente Daten keinen Checkout vortäuschen. Sequenz-Auswertungen
sind eine separate Folgeaufgabe.

### Phase 7 — Firebase-Projekt angelegt, `google-services.json` versioniert

Firebase-Console-Stand (eingerichtet 2026-10-01) ins Repo übernommen — **kein Gradle-/Feature-Code**,
kein `google-services`-Plugin; die Datei ist bis zur Gradle-Einbindung inert.

**Was:**
- **`.gitignore`:** Ausnahme `google-services.json` (Block „# Google Services") entfernt;
  `*.jks`/`*.keystore` bleiben ignoriert. **`app/google-services.json`** eingecheckt.
- **Console-Stand** in [FIREBASE.md](FIREBASE.md#projekt-setup-firebase-console): Projekt `tomsdarts`
  (Spark), Android-App `com.mechanicel.tomsdarts` mit Debug-SHA-1/-256, Google-Anbieter in
  Authentication, Firestore `(default)` in `europe-west3` im Produktionsmodus ohne Backups,
  Analytics auf Projektebene noch verknüpft.
- **ROADMAP Phase 7:** Projektanlage abgehakt, Gradle-Einbindung als eigener offener Punkt; neu:
  API-Key einschränken, App Check (Play Integrity), Release-/Play-App-Signing-SHA eintragen.
- **BACKLOG:** Support-Mail umstellen; Entscheidung zur Analytics-Verknüpfung (Tom).

**Warum:** ADR-0023 sieht vor, `google-services.json` zu versionieren. Die Datei ist kein Geheimnis
(steckt in jeder APK); geschützt wird über Security Rules, SHA-Bindung, API-Key-Einschränkung und
App Check. Service-Account-Keys, Release-Keystore und deren Passwörter dürfen nie ins Repo.

**Auswirkung:** Keine Laufzeitänderung, Offline-Kern unberührt. `./gradlew test` und `./gradlew lint`
grün.

**Umsetzungsnotiz:** GitHub-Secret-Scanning kann den Firebase-API-Key melden — bekannter Fehlalarm.
Für die Auth-Umsetzung: Credential Manager braucht die Web-Client-ID (`client_type` 3) als
`serverClientId`. Die veraltete Regionsangabe `europe-west1` im FIREBASE-Datenschutzabschnitt wurde
auf den tatsächlichen Stand `europe-west3` korrigiert.

### Phase 5 — Sequenz-/Reihenfolge-Auswertungen (erster Dart, Positionen, Übergänge, Aufnahme-Muster)

Reihenfolge-Auswertungen aus ADR-0005 als **pure Funktion** auf dem Domänenmodell aus
ADR-0034 — **keine UI, keine DAO-/Schemaänderung**. Definitionen in
[ADR-0036](decisions/0036-analytics-sequenz-auswertungen.md).

**Was:**
- **`analytics/Sequences.kt`:** `computeSequenceStats(legs, playerId, topN = 10): SequenceStats`
  über alle Modi mit
  - **erstem Dart** je Aufnahme (`firstDart` je `HitField`, `mostFrequentFirstDart` + Anteil),
  - **Dart-Positionen 1/2/3** (`byPosition: List<PositionStats>`: Darts, Feldverteilung, nur für
    X01 Punkte und `averagePoints` je Dart),
  - **Übergängen** Feld → nächstes Feld innerhalb einer Aufnahme (`transitions` Top-N +
    vollständige `transitionMatrix` als Lookup),
  - **häufigsten Aufnahmen** als geordnete Sequenz (`topOrderedVisits`) und ungeordnete
    Kombination (`topCombinations`, Multiset kanonisch sortiert).

**Warum:** ADR-0005 nennt „welche Felder in welcher Reihenfolge, der erste Dart, Sequenzen" als
Auswertungsziel; der spätere Analytics-Screen bekommt damit eine stabile, fertig sortierte API.

**Verhalten / Produktentscheidungen:**
- Konventionen wie ADR-0035: Filter per `playerId`, Aufnahmen ohne Darts übersprungen,
  Bust-Darts zählen als geworfen, `null` statt Division durch 0.
- **Dart-Punkte bei Bust:** jeder Dart einer Bust-Aufnahme zählt **0** (Dart-`value` wird
  ignoriert), konsistent mit der Aufnahmen-Wertung. Positions-Punkte nur in X01-Legs, sonst
  `averagePoints == null`.
- Aufnahmen mit < 3 Darts (Checkout, Bust-Abbruch) zählen in erster Dart, Positionen und
  Übergänge, **nicht** in die 3-Dart-Muster (`incompleteVisits` separat ausgewiesen).
- Stabile Sortierung: Anzahl absteigend, dann Feld-Ordnung (Segment, Multiplier); beim
  meistgetroffenen ersten Dart gewinnt bei Gleichstand das kleinere Feld.

**Tests:** `SequencesTest` (17, handgerechnet: erster Dart über mehrere Legs inkl. Gleichstand,
Positions-Averages mit Bust und 1–2-Dart-Aufnahmen, Bust mit inkonsistentem `totalScored`,
X01/Nicht-X01-Mischung, Übergänge inkl. Bull/Miss, Top-N und Gleichstand, geordnet vs.
ungeordnet, kurze Aufnahmen, `dartIndex`-Sortierung, Mehrspieler-Filter, leere Eingabe,
`topN` 0/negativ/Default). Gesamt **899 grün**, Lint grün.

**Umsetzungsnotiz:** Position = Platz in der nach `dartIndex` sortierten Aufnahme; Darts
jenseits Position 3 werden für die Positionen ignoriert. Die Feld-Ordnung entspricht der von
`HitDistribution.byField`. Mehr-Aufnahmen-Sequenzen (z.B. „nach einer 180") sind nicht
Bestandteil und additiv ergänzbar.

### Phase 5 — Analytics-Screens, Lieferung 1/2: Spieler-Statistik-Screen

Erste Oberfläche für die Analytics-Schicht (ADR-0034/0035): eine Statistik je Spieler.
Entscheidungen in [ADR-0037](decisions/0037-analytics-screens.md). Lieferung 2 (Match-Statistik,
Match-Liste im Spieler-Screen, Button im Sieg-Panel) folgt; der Roadmap-Punkt bleibt bis dahin offen.

**Was:**
- **Einstieg:** neuer erster Eintrag „Statistik" im Overflow-Menü der Spielerliste
  (`PlayerListItem`, `ProfileScreen(onShowStats)`); `MainActivity` schaltet auf
  `SCREEN_PLAYER_STATS` mit `statsPlayerId` (überlebt Konfigurationswechsel), Zurück über
  TopAppBar und System-Zurück.
- **`ui/stats/`:** `PlayerStatsScreen` (zustandslose `PlayerStatsContent` + Previews),
  `PlayerStatsViewModel` (`provideFactory(playerId)`), `PlayerStatsUiState` (Loading, Empty,
  Content, Error, PlayerNotFound; Abschnitte als sealed `StatsSectionUi`), `StatsComponents`
  (`StatTile`, `StatTileGrid`, `StatsSectionHeader`, `HitDistributionSection`, Zustände),
  `StatsFormat` (pure Formatierung, `statGridColumns`, Felder-Liste, Filter-Reihenfolge).
- **Abschnitte:** Modus-Filter (nur gespielte Modi, ab zwei Modi sichtbar) → Übersicht
  (Matches, Siege) → X01-Kennzahlen (3-Dart-/First-9-Average, Checkout-Quote mit Hits/Versuchen,
  höchster Checkout, Legs gewonnen von gespielt, Darts) → Trefferverteilung (Ring-Anteile,
  Balkenliste je Segment, Top 10 + aufklappbar).
- **Strings** im Abschnitt `<!-- Statistik -->`.

**Warum:** ADR-0005 — Kennzahlen sollen für Spieler sichtbar werden; die Berechnung existierte
bereits als pure Funktionen.

**Auswirkung:** Rein lokal, keine neue Abhängigkeit, keine DAO-/Schemaänderung. Profil-Menü hat
einen zusätzlichen Eintrag.

**Tests:** `StatsFormatTest` (11, Formatierung inkl. `null` und fremder Default-Locale,
`statGridColumns` an den Grenzen 240/480 und mit fontScale, Felder-Sortierung,
Filter-Reihenfolge), `PlayerStatsViewModelTest` (7, Robolectric + In-Memory-Room: Loading →
Content, Empty, PlayerNotFound, Filter-Liste in Katalog-Reihenfolge, Filter ausgeblendet bei
einem Modus, X01Empty, Filterwechsel). Gesamt **917 grün**, Lint ohne neue Warnungen.

**Umsetzungsnotiz:** Daten werden einmal geladen und je Filter im Speicher neu berechnet
(`flowOn(computeDispatcher)`, Default `Dispatchers.Default`, in Tests der Test-Dispatcher). Ein
Filter auf einen Modus, der nicht in der Filter-Liste ist (oder bei ausgeblendetem Filter), gilt
als „Alle". `X01Empty` greift, wenn im Filter keine X01-Darts vorliegen. Abweichend vom
Design-Entwurf sind `stats_distribution_show_all`, `stats_checkout_cd` und `stats_hit_row_cd`
Plurals (Lint `PluralsCandidate`), `stats_ring_cd` nutzt den Plural `stats_darts_count`, und die
TalkBack-Ring-Aufteilung („davon Single 3, Triple 2") wird aus `stats_ring_*` zusammengesetzt,
damit Nullwerte entfallen. `formatMatchDate` ist für Lieferung 2 bereits vorhanden und getestet.

### Phase 5 — Analytics-Screens: Abschnitt „Wurfmuster" im Spieler-Statistik-Screen

Die Sequenz-Auswertungen ([ADR-0036](decisions/0036-analytics-sequenz-auswertungen.md)) werden im
Spieler-Statistik-Screen sichtbar. Entscheidungen ergänzt in
[ADR-0037](decisions/0037-analytics-screens.md) (Punkt 6). Der Roadmap-Punkt „Analytics-Screens"
bleibt offen (Match-Screen folgt und verwendet `SequenceSection` wieder).

**Was:**
- **Neuer Abschnitt „Wurfmuster"** nach der Trefferverteilung (`StatsSectionUi.Sequences`), auf
  derselben nach Modus gefilterten Leg-Liste: *Erster Dart* (häufigster erster Treffer ohne Miss,
  Gleichstand „T-20 / 20 +1", Anteil „erster Dart daneben" mit „12 / 150"), *Nach Dart-Position*
  (Ø Punkte je Dart 1/2/3 + „≈ … je Aufnahme", nur mit X01-Darts — bei Nicht-X01-Filtern entfällt
  der Block), *Häufigste Aufnahmen* (ungeordnete Kombinationen, absteigend notiert) und *Häufigste
  Folgen* („T-20 → 20"), je mit Balken relativ zur ersten Zeile.
- **`ui/stats/SequenceFormat.kt`** (pur): `SequenceSectionUi`, `toSequenceSectionUi()`,
  `favoriteFirstFields`, Rauschfilter (Anzahl ≥ 2), `visibleSequenceRows` (Top 5/alle),
  `hitFieldShortLabel`/`hitFieldSpokenLabel` (über `dartShortLabel`/`dartSpokenLabel`),
  Muster-/Folgen-Labels, `positionGridColumns` (≥ 264 dp effektiv → 3 Spalten, sonst 1).
- **`ui/stats/SequenceSection.kt`**: zustandsloses, wiederverwendbares Composable + Previews
  (X01, Gleichstand inkl. Miss, nur Cricket, Listen leer, 320 dp, 200 % Schrift, Querformat).
- **`StatsComponents`:** gemeinsamer Balken `StatBar(fraction)` (aus `HitRow` herausgezogen),
  `StatTileGrid(columnsFor = …)` für eigene Spaltenregeln, `StatsSubHeader` paketweit nutzbar.
- **Strings** `stats_seq_*` im Abschnitt `<!-- Statistik -->`.
- **Review-Nachträge aus PR #49:** Mindestbreite 2 dp der Trefferbalken greift jetzt (Modifier-
  Reihenfolge `widthIn` vor `fillMaxWidth(fraction)`); kein Loading-Flackern mehr, wenn der Screen
  nach dem `WhileSubscribed`-Timeout zurückkehrt — es wird weiterhin neu geladen, Loading aber nur
  beim ersten Laden und nach Retry/Fehler emittiert.

**Warum:** ADR-0005/ADR-0036 — Wurfgewohnheiten (erster Dart, Positionen, typische Aufnahmen)
sollen für Spieler sichtbar werden; die Berechnung lag bereits als pure Funktion vor.

**Auswirkung:** Rein lokal, keine neue Abhängigkeit, keine DAO-/Schemaänderung. Der
Spieler-Statistik-Screen hat einen weiteren Abschnitt.

**Tests:** `SequenceFormatTest` (21: Favorit ohne Miss, Gleichstand absteigend inkl. „+N", nur
Misses, Miss-Anteil inkl. 0 %, leere Stats, Positionen `null` ohne X01 inkl. End-to-End über
`computeSequenceStats` mit Cricket/X01, Rauschfilter, Top 5/alle, Feld-Labels kurz/gesprochen,
absteigende Muster-Notation, Pfeil-Label, Spalten-Grenze 264 inkl. fontScale);
`PlayerStatsViewModelTest` (+3: Fehler bei geschlossener DB, Retry Loading → Error → Loading →
Content, Neuladen nach Timeout ohne Loading; bestehende Tests um den Wurfmuster-Abschnitt nach der
Trefferverteilung und den Wegfall der Positionen bei Cricket erweitert). Gesamt **941 grün**, Lint
ohne neue Warnungen.

**Umsetzungsnotiz:** Pfeil („ → ") und Feld-Trenner („ · ") sind wie die Feld-Kurzlabels
nicht-lokalisierte Glyphen-Konstanten in `SequenceFormat.kt` (statt `stats_seq_field_separator`/
`stats_seq_transition_label`). Abweichend vom Design-Entwurf sind `stats_seq_show_all` und
`stats_seq_miss_cd` Plurals (Lint `PluralsCandidate`, wie `stats_distribution_show_all`/
`stats_checkout_cd`). `StatTileGrid` erhält statt eines festen `columns: Int?` eine Spaltenregel
`(maxWidth, fontScale) -> Int`, weil die Breite erst innerhalb des Rasters bekannt ist. Das
Loading-Gating merkt sich den Retry-Trigger des letzten erfolgreichen Ergebnisses
(`loadedTrigger`); ein Fehler setzt ihn nicht, sodass ein erneuter Versuch wieder Loading zeigt.

### Phase 5 — Analytics-Screens, Lieferung 2/2: Match-Statistik, Matches-Liste, Sieg-Panel-Button

Zweite und letzte Lieferung der Analytics-Screens; der Roadmap-Punkt „Analytics-Screens (pro
Spieler / pro Match)" und damit **Phase 5 sind abgeschlossen**. Entscheidungen ergänzt in
[ADR-0037](decisions/0037-analytics-screens.md) (Punkt 7).

**Was:**
- **Match-Statistik-Screen** (`ui/stats/MatchStatsScreen.kt`, `MatchStatsViewModel.kt`,
  `MatchStatsUiState.kt`): Kopf-Panel (Modus, Datum, „Sieger: …"/„Kein Sieger"/„Nicht beendet",
  „Legs gespielt"), ein Abschnitt je Teilnehmer in Sitzreihenfolge (X01: sechs Kacheln wie im
  Spieler-Screen; andere Modi: „Legs gewonnen" + „Darts geworfen" und einmal der Hinweis „nur
  für X01"), Sieger mit „· Sieger", Trefferverteilung **und** Wurfmuster des per einer
  gemeinsamen Spieler-Chip-Reihe gewählten Teilnehmers, Legs-Liste. Zustände Loading, Empty
  (Kopf bleibt), Content, Error/Retry, NotFound.
- **Einstieg A — Matches-Liste** als letzter Abschnitt im Spieler-Screen (`StatsSectionUi.Matches`,
  Modus-Filter beachtet, neueste zuerst, „Sieg"/„Niederlage"/„Nicht beendet" + „›"); Tap öffnet
  die Match-Statistik, „Zurück" führt zum Spieler-Screen.
- **Einstieg B — Button „Match-Statistik"** im Sieg-Panel nach dem Endstand
  (`GameUiState.MatchWon.matchId`, `GameScreen(onShowMatchStats)`); „Zurück" führt zur Profilliste.
  Die `matchId` ist `null`, bis Sieg-Aufnahme, Leg- und Match-Abschluss persistiert sind (danach im
  `winFinalizeJob` nachgereicht); so lange ist der Button deaktiviert.
- **Navigation:** `SCREEN_MATCH_STATS`, `statsMatchId`, `matchStatsBackTo` in `MainActivity`.
- **`MatchRepository.getMatch(id)`** (dünnes Durchreichen von `MatchDao.getById`).
- **Gemeinsame Bausteine** in `StatsComponents`: `x01MetricTiles`, `statValueTile`, `legsWonTile`,
  `dartsThrownTile`, `StatsFilterChip` (vorher privat im Spieler-Screen).
- **Review-Nachtrag aus PR #49:** Der Spieler-Screen zeigt „Noch keine Spiele" nur noch, wenn der
  Spieler weder Legs mit eigenen Aufnahmen **noch** Matches hat — wer nur an Matches ohne eigene
  Aufnahme teilnahm, sieht Übersicht und Match-Liste.

**Warum:** ADR-0005 — Kennzahlen sollen auch pro Match sichtbar sein; direkt nach dem Spiel
(Sieg-Panel) und aus der Historie des Spielers erreichbar.

**Auswirkung:** Rein lokal, keine neue Abhängigkeit, keine DAO-/Schemaänderung. Neuer Screen,
neuer Abschnitt im Spieler-Screen, neuer Button im Sieg-Panel.

**Tests:** `MatchStatsViewModelTest` (11: X01 mit zwei Spielern inkl. Kennzahlen/Sieger/Legs,
Spieler-Chip-Wechsel aktualisiert Trefferverteilung und Wurfmuster inkl. Fallback, Nicht-X01,
unbeendet mit Sets, Spieler ohne Aufnahme, gelöschte Spieler als ein Abschnitt inkl. Sieger,
„Kein Sieger", NotFound, Empty, Error, Retry); `PlayerStatsViewModelTest` (+2: Matches-Abschnitt
mit Filter/Reihenfolge/Ergebnissen, Content statt Empty bei Match ohne eigene Aufnahme; bestehende
Abschnitts-Erwartungen um „matches" ergänzt); `GameViewModelTest` (+2, +1 Assertion: `matchId` im
Sieg-Zustand, auch nach Sieg zurücknehmen und erneutem Sieg; `matchId` erst nach persistiertem
Match-Abschluss — per hängendem `MatchDao.update`); `MatchRepositoryTest` (+1: `getMatch`). Gesamt
**957 grün** (Debug-Unit-Tests), Lint ohne neue Warnungen.

**Umsetzungsnotiz:** Gelöschte Spieler laufen intern unter `DELETED_PARTICIPANT_KEY = -1`: Aufnahmen
mit `playerId = null` (bzw. ohne bekannten Teilnehmer) werden vor der Berechnung auf diesen
Schlüssel umgeschrieben, damit die puren Kennzahl-Funktionen (`playerId: Long`) unverändert
bleiben; abgeschlossene Legs/Matches ohne bekannten Sieger gelten bei gelöschtem Teilnehmer als
von ihm gewonnen (Legs/Matches werden immer mit Sieger abgeschlossen). Die Legs-Liste kommt aus
`MatchRepository.getLegs` (auch Legs ohne Aufnahme), die Kennzahlen aus `legsForMatch`. „Set S ·
Leg N" erscheint nur bei `setsToWin > 1` (die Engine setzt `setNumber` immer). Die Spieler-Chip-
Reihe ist erst ab zwei Teilnehmer-Abschnitten sichtbar. Im Spieler-Screen ersetzt Padding je
Abschnitt das `spacedBy` der `LazyColumn`, damit die Match-Zeilen (eigene Lazy-Items +
`HorizontalDivider`) dicht folgen.

**Review-Nachträge (PR #51):**
- **Race Einstieg B behoben:** `MatchWon.matchId` ist jetzt `Long?` und wird erst nach
  `finishLegAndMatch` gesetzt; der Button ist bis dahin deaktiviert (vorher konnte ein schneller Tap
  ein Match mit `endedAt = null` und ohne Sieg-Aufnahme laden). Der Undo-nach-Sieg-Pfad bleibt
  unverändert (wartet weiter auf den `winFinalizeJob`).
- **Match-Zeile ohne `ListItem`:** eigene `Row` (Modus `bodyLarge`, Datum `bodyMedium`, rechts
  Ergebnis + „›", ≥ 48 dp, 12 dp vertikal), damit der Text bündig mit den Überschriften steht (vorher
  32 statt 16 dp Einzug). Rolle/Klick-Aktion kommen nur noch aus `clickable`; die Ansage setzt
  `semantics(mergeDescendants = true) { contentDescription }` (kein `clearAndSetSemantics`, damit die
  Aktion sicher erhalten bleibt).
- KDoc-Korrekturen: „existiert nicht (mehr)" (`MatchStatsUiState.NotFound`,
  `PlayerStatsUiState.PlayerNotFound`); `AnalyticsLeg.winnerId` ist nur `null`, wenn das Leg offen
  oder der Gewinner gelöscht ist (seit ADR-0028 liefert der Rangvergleich immer einen Sieger).

### Phase 6 — Datengetriebenes Delight-Trigger-System (Bedingung → Animation/Text)

Erster Punkt der Delight-Schicht: Regelwerk und Anbindung an den Spielablauf, noch **ohne**
Produkt-Trigger und ohne Animation (eigene Roadmap-Punkte). Entscheidungen in
[ADR-0038](decisions/0038-delight-trigger-system.md).

**Was:**
- **Pures Paket `delight`:** `DelightVisit` (Darts, Bust, Modus, gewertete Summe, `checkout`,
  `legEnded`, Werfer, abgeleitet `dartSum`), `DelightTrigger` (ID, Priorität, Bedingung,
  Darstellung), `DelightPresentation` (`DelightAnimation`-Enum + Text-Schlüssel),
  `DelightEvent` (monotone `id`, Trigger-ID, Darstellung, Aufnahme, `playerId`),
  `evaluateDelight` / `DelightRegistry` (höchstens ein Event, höchste Priorität gewinnt, bei
  Gleichstand die Registrierungsreihenfolge; doppelte IDs werden abgelehnt) und
  `ProductDelightTriggers.ALL` (vorerst leer).
- **`GameViewModel`:** wertet jede abgeschlossene Aufnahme (regulär schon beim dritten Dart,
  Bust, Leg-/Match-Gewinn, alle Modi) gegen die injizierbare `delightRegistry` aus (Default
  `DelightRegistry.DEFAULT`). Neu: `delightEvents: StateFlow<DelightEvent?>`,
  `onDelightDismissed(id)`, Konstante `DELIGHT_MAX_HOLD_MILLIS = 6000`.
  `TurnReviewUi.heldForDelight` zeigt an, dass der Pausen-Timer auf die Feier wartet.

**Warum:** ADR-0006 verlangt ein datengetriebenes, erweiterbares Trigger-System; die
Produkt-Trigger und die Animationen bauen darauf auf.

**Auswirkung:** Keine sichtbare Änderung, solange die Produkt-Registry leer ist (der Timer der
Kontrollpause läuft dann wie bisher). Rein lokal, keine neue Abhängigkeit, keine
Schemaänderung.

**Tests:** `DelightRegistryTest` (19: kein Trigger/kein Treffer → `null`, Darstellung/Aufnahme/ID
im Event, Priorität unabhängig von der Reihenfolge, Gleichstand, Abbruch nach erstem Treffer,
Determinismus, Bust-/Nicht-Bust-/Checkout-Bedingungen (Madhaus), ADR-0006-Trigger als
Machbarkeitsnachweis, `dartSum` vs. `scored`, Registry-Kopie, doppelte IDs, `EMPTY`/`DEFAULT`);
`GameViewModelDelightTest` (19: Event beim dritten Dart mit Aufnahme-Daten, kein Event bei
Nicht-Treffer und Teilaufnahme, Priorität, leere Produkt-Registry, Timer wartet auf Dismiss und
läuft danach mit voller Dauer, Sicherheitsnetz, „Weiter" während der Feier, „Korrigieren"
während gehaltenem Timer inkl. veralteter Dismiss-ID, Cross-Turn-Undo, Bust, Leg- und
Match-Gewinn inkl. „Sieg zurücknehmen", Count Up und modusgebundener Trigger, werfende Bedingung,
rundenbasiertes Leg-Ende in Count Up (`legEnded` ohne `checkout`), `scored` in Cricket, doppelter
Dismiss). Gesamt **995 grün** (Debug-Unit-Tests), Lint ohne neue Warnungen.

**Umsetzungsnotiz:** Ausgelöst wird in `onDart` direkt nach `turnEnded`, weil die Aufnahme dort
bereits persistiert und auf dem Undo-Stapel liegt; „Weiter" wendet nur noch den Spielerwechsel
an. Das Event-Muster folgt `bustEvents` (`StateFlow`); `onDelightDismissed` setzt den Wert
zurück, sodass nach einer Konfigurationsänderung nichts erneut abgespielt wird. Bei einer Feier
in der Kontrollpause läuft als `turnReviewJob` zuerst das Sicherheitsnetz (6000 ms, danach wie
ein Dismiss), nach dem Dismiss der normale Pausen-Timer. „Weiter" und „Korrigieren" brechen
beides über denselben Job ab. Undo wertet nie aus und lässt ein ausstehendes Event stehen; ein
erneuter Abschluss der Aufnahme vergibt eine neue ID. `checkout` entspricht
`MatchDartResult.legWon` (Werfer beendet das Leg selbst), `legEnded` entspricht
`legWinnerId != null`. Für die UI-Folgeaufgabe: Die Fortschrittsanzeige der Kontrollpause
(`GameScreen`, aktuell `LaunchedEffect(Unit)`) muss erst bei `heldForDelight == false` starten.

**Review-Nachträge (PR #52):**
- **Roadmap-Reihenfolge:** „Stumme Vollbild-Animationen, Auto-Dismiss" steht jetzt vor den
  Produkt-Triggern, dahinter neu „App-Einstellungen-Grundgerüst (lokal) mit Schalter
  ‚Feier-Animationen'". Ohne UI-Konsumenten würde jede Feier die Kontrollpause 6 s + 1,5 s halten,
  ohne dass etwas zu sehen ist (ADR-0038, Konsequenzen).
- **Robustheit:** `emitDelight` fängt Ausnahmen werfender Bedingungen ab (`runCatching`) und
  behandelt sie wie keinen Treffer.
- `DelightRegistry` sortiert die Trigger einmal bei der Konstruktion vor; Delight-Imports im
  `GameViewModel` alphabetisch.
- ADR-0038 präzisiert: Ein Event geht nur in der Kontrollpause verloren (Sicherheitsnetz nach
  6 s); UI-Hinweise zu `onDelightDismissed` trotz übersprungener Wiederholung und zum
  Deduplizieren per Gleichheit (die `id` beginnt je ViewModel bei 1).
- Zusätzliche Tests: werfende Bedingung, rundenbasiertes Leg-Ende, `scored` in Cricket, doppelter
  Dismiss.

### Phase 6 — Stumme Vollbild-Animationen, Auto-Dismiss

UI-Konsument des Delight-Trigger-Systems: Feiern erscheinen als stummes Vollbild-Overlay über
dem Spiel und schließen sich von selbst. Entscheidungen in
[ADR-0039](decisions/0039-delight-overlay.md).

**Was:**
- **Neu `ui.delight`:** `DelightOverlay` (Scrim, Animationsebene, Textkarte; blockiert die
  Eingabe, Tippen/Zurück schließt), `DelightAnimations` (Konfetti, Waschmaschine,
  Rentnerdreieck, allgemeiner Ring; nur `Animatable`/`Canvas`/`graphicsLayer`/`PathMeasure`),
  pure `DelightTiming` (Dauer je Typ, Deckel unter dem Sicherheitsnetz, Restzeit), pure
  `ConfettiParticles` (`generateConfetti`, `particlePosition`), pure `DelightSession`
  (`ActiveDelight` speichern/wiederherstellen, `planDelightIntake`), `DelightTexts`
  (Text-Schlüssel → `R.string`, Fallback auf den allgemeinen Text), `rememberReducedMotion()`.
- **Neu `delight.DelightTextKeys`:** einzige Definitionsstelle der Text-Schlüssel
  (`ONE_EIGHTY`, `WASHING_MACHINE`, `RENTNERDREIECK`, `GENERIC`) für die Produkt-Trigger.
- **`GameScreen`:** sammelt `delightEvents`, hält die laufende Feier über Rotation und
  Prozess-Tod, quittiert jedes Schließen per `onDelightDismissed(id)`, neuer Parameter
  `delightEnabled` (Default `true`). `GameScreenContent` bekommt `delight`/`onDelightDismiss`;
  der Fortschrittsbalken der Kontrollpause startet erst bei `heldForDelight == false`.
- **Strings:** `delight_180_*`, `delight_washing_machine_*`, `delight_rentnerdreieck_*`,
  `delight_generic_title`, `delight_dismiss_action`, `delight_player_prefix`.
- ADR-0038 „Konsequenzen": begründet, warum der Schalter „Feier-Animationen" vor den
  Produkt-Triggern kommt.

**Warum:** ADR-0006 verlangt stumme, selbst verschwindende Feiern; ADR-0038 macht den
UI-Konsumenten zur Vorbedingung für die Produkt-Trigger.

**Auswirkung:** Solange `ProductDelightTriggers.ALL` leer ist, bleibt das sichtbare Verhalten
unverändert. Mit Triggern läuft eine Feier über dem Spiel; die Kontrollpause startet danach
mit voller Dauer. Keine neue Abhängigkeit, keine Schemaänderung, rein lokal.

**Tests:** `ConfettiParticlesTest` (10: Seed-Determinismus, Anzahl und Grenzen, Wertebereiche,
Formenmix, Start bei t = 0, monoton fallendes y, Formel, Partikelzahl je Breite),
`DelightTimingTest` (9: Dauer je Typ, reduzierte Bewegung, Deckel unter
`DELIGHT_MAX_HOLD_MILLIS`, TalkBack-Verlängerung, Restzeit inkl. zurückgesetzter Uhr),
`DelightSessionTest` (15: Speichern/Wiederherstellen, abgelaufen → nichts, kaputte Daten,
Annahme: neu, ersetzen, nach Rotation laufend/übersprungen, Dedupe per Gleichheit,
abgeschaltet), `DelightLayoutTest` (7: Illustrationsgröße Hoch-/Querformat, große Schrift,
gleichseitiges Dreieck), `DelightTextsTest` (6, Robolectric: jeder Schlüssel hat einen
eigenen Text, Fallback, Spielernamen-Format), `DelightPlayerNameTest` (6). Gesamt **1048 grün**
(Debug-Unit-Tests), Lint ohne neue Warnungen.

**Umsetzungsnotiz:** Die Anzeigedauer läuft als `delay()` im Wrapper, nicht über die
Animations-Uhr (Animator-Skala 0). Die TalkBack-Verlängerung ist auf 5000 ms gedeckelt
(`DELIGHT_MAX_HOLD_MILLIS` − 1000 ms Puffer), damit der Dismiss der UI immer vor dem
Sicherheitsnetz des ViewModels ankommt. Nach Rotation zeigt eine fortgesetzte Feier ihr
statisches Endbild mit der Restzeit; abgelaufene Feiern werden beim Wiederherstellen verworfen
und das noch ausstehende Event trotzdem quittiert. Das Overlay schließt per `pointerInput`
statt `clickable`, damit die Karten-Semantik nicht in einen ganzflächigen Klick-Knoten
verschmilzt. Abweichungen von der Design-Vorgabe: Konfetti-Partikel tragen eine eigene
Pendel-Frequenz (`sway`, die Vorgabe nannte „phase" ohne Feld); der Ring der allgemeinen Feier
liegt hinter der Karte statt in einer eigenen Illustrationsfläche; gespeichert wird der
Text-Schlüssel als String (Schlüssel sind Strings, kein Enum). Einen host-seitigen
Compose-UI-Test gibt es nicht (keine Infrastruktur im Projekt), abgesichert sind die puren
Teile und Previews.

**Review-Nachträge (PR #53):**
- **Prozess-Tod verschluckte die erste Feier:** Der Dedupe-Zustand lag in `rememberSaveable` und
  überlebte den Prozess-Tod, die IDs des neuen ViewModels beginnen aber wieder bei 1. Jetzt
  hält das ViewModel ihn selbst (`lastShownDelightId`, `onDelightShown(id)`). Die gespeicherte
  Feier trägt `delightSessionToken` (UUID je ViewModel-Instanz) und wird nur bei gleicher
  Instanz wiederhergestellt. Eine alte Sitzung wird verworfen und nicht quittiert.
- **Barrierefreiheit:** Die Live-Region sitzt jetzt an der Karte mit der vollen Beschreibung;
  der Spiel-Inhalt darunter ist während einer Feier für TalkBack ausgeblendet.
- **Paketabhängigkeit:** `DelightTiming.MAX_DISPLAY_MILLIS` ist eine eigene Konstante (5000 ms)
  statt eines Bezugs auf `GameViewModel`; der Test sichert den Abstand von 1 s zum
  Sicherheitsnetz ab.
- Tippfehler im Testnamen behoben. Zusätzliche Tests: Wiederherstellen mit fremder
  Sitzungs-Kennung, altes Speicherformat, „neues ViewModel mit ID 1 nach gespeicherter ID 1
  wird angezeigt" (pur und im `GameViewModelDelightTest`), `onDelightShown` quittiert nicht.
  Gesamt **1052 grün** (Debug-Unit-Tests), Lint ohne neue Warnungen.

### Phase 6 — App-Einstellungen-Grundgerüst (lokal) mit Schalter „Feier-Animationen"

Erste App-weite Einstellung: Feiern lassen sich abschalten, bevor die Produkt-Trigger kommen.
Entscheidungen in [ADR-0040](decisions/0040-app-einstellungen-datastore.md).

**Was:**
- **Neue Abhängigkeit** `androidx.datastore:datastore-preferences` 1.2.1 (neueste stabile
  Version, Alias `androidx-datastore-preferences`).
- **Neu `data.settings`:** `AppSettings` (einzige Stelle mit Defaults, `delightEnabled = true`),
  `Context.settingsDataStore` (prozessweiter Delegate, Datei `settings`, korrupte Datei →
  leere Preferences), `SettingsRepository` (`settings: Flow<AppSettings>` mit Defaults bei
  `IOException`, `setDelightEnabled`). `AppContainer.settingsRepository`.
- **Neu `ui.settings`:** `SettingsScreen`/`SettingsScreenContent`/`SettingsScreenCallbacks`
  (Abschnitt „Spiel", Schalter-Zeile als ein `toggleable`, System-Hinweis bei abgeschalteten
  Animationen, Snackbar bei Schreibfehler, Previews), `SettingsUiState` (`Loading`/`Content`),
  `SettingsViewModel` (`uiState`, `setDelightEnabled`, `saveError`, `onSaveErrorShown`).
- **Spielerliste:** Zahnrad ganz rechts in der TopAppBar (nur Normalmodus) öffnet die
  Einstellungen (`ProfileScreen(onOpenSettings)`).
- **`MainActivity`:** neuer Screen `settings`; sammelt die Einstellungen und reicht
  `delightEnabled` an `GameScreen` durch (Option A, `GameViewModel` unverändert).
- **Strings:** `settings_title`, `settings_open_cd`, `settings_section_game`,
  `settings_delight_title`, `settings_delight_summary`, `settings_system_animations_off`,
  `settings_save_error`.

**Warum:** [ADR-0038](decisions/0038-delight-trigger-system.md) verlangt den Schalter vor den
Produkt-Triggern; [ADR-0039](decisions/0039-delight-overlay.md) hat `delightEnabled` im
`GameScreen` vorbereitet.

**Auswirkung:** Neuer Einstellungs-Bildschirm. Mit „Feier-Animationen" aus erscheint keine
Feier, und die Kontrollpause läuft ohne Verzögerung mit ihrer normalen Dauer. Ohne Änderung
bleibt alles wie bisher (Default an). Room-Schema unverändert, rein lokal, kein Netz.

**Tests:** `SettingsRepositoryTest` (9: Default an, Ausschalten, neue Instanz auf derselben
Datei liest den Wert, zurück auf an, korrupte Datei ohne Handler → Defaults, korrupte Datei mit
dem Produktiv-Handler → Defaults und wieder beschreibbar, `IOException` → Defaults, andere Fehler
werden weitergeworfen, gleicher Wert emittiert nicht erneut), `SettingsViewModelTest` (4:
Loading → Content, Umschalten, Schreibfehler → `saveError` bei unverändertem Wert,
doppeltes Umschalten idempotent), `GameViewModelDelightTest` (+1: abgeschaltete Feier wird
sofort quittiert, die Kontrollpause endet nach ihrer normalen Dauer), `AppContainerTest`
(+ `settingsRepository`). Gesamt **1066 grün** (Debug-Unit-Tests), Lint ohne neue Warnungen.

**Umsetzungsnotiz:** `SettingsRepositoryTest` nutzt eine echte Datei, aber `OkioStorage` mit dem
`PreferencesSerializer` statt der `File`-Storage der App: deren `File.renameTo` scheitert auf
Windows-Hosts beim zweiten Schreiben (Zieldatei existiert), auf Android nicht. Jeder DataStore
läuft in einem Kind-Scope von `backgroundScope`; vor dem Öffnen einer zweiten Instanz auf
derselben Datei wird die erste gecancelt. Abweichungen von der Design-Vorgabe: Der
System-Hinweis nutzt den bestehenden Helfer `rememberReducedMotion()` (gleiche Prüfung
`ANIMATOR_DURATION_SCALE == 0`) statt eines eigenen `Settings.Global`-Aufrufs.
`SettingsScreenCallbacks` hat zusätzlich `onSaveErrorShown` (für die Snackbar).
Der DataStore-Delegate bekommt zusätzlich einen `ReplaceFileCorruptionHandler`, damit nach
einer korrupten Datei wieder gespeichert werden kann.

### Phase 6 — Trigger: 180, Waschmaschine, Rentnerdreieck

Die ersten drei Produkt-Trigger: Feiern sind jetzt im Spiel sichtbar. Entscheidungen in
[ADR-0041](decisions/0041-produkt-trigger-180-waschmaschine-rentnerdreieck.md).

**Was:**
- **`ProductDelightTriggers`** (`delight/DelightRegistry.kt`): `ALL` enthält jetzt
  `ONE_EIGHTY` (ID `180`, `CONFETTI`, Priorität 100), `WASHING_MACHINE` (ID `washing_machine`,
  `SPIN`, 50) und `RENTNERDREIECK` (ID `rentnerdreieck`, `TRIANGLE`, 50). Die Bedingungen sind
  öffentliche pure Funktionen (`isOneEighty`, `isWashingMachine`, `isRentnerdreieck`), die
  Prioritäten Konstanten (`PRIORITY_MAX_SCORE`, `PRIORITY_PATTERN`).
- **Regeln:** nur vollständige Aufnahmen mit genau drei Darts ohne Bust, in allen Modi,
  bewertet auf den physischen Würfen. 180 = dreimal Triple 20. Waschmaschine = alle drei auf
  20/5/1, nicht alle auf 20. Rentnerdreieck = alle drei auf 19/7/3, nicht alle auf 19
  (analog zur Waschmaschine; ADR-0006 per Update-Notiz ergänzt).
- **Fix (Review-Hinweis aus PR #54):** Die Speicherfehler-Snackbar im Einstellungs-Bildschirm
  wird jetzt auch beim Verlassen quittiert (`try`/`finally` um `showSnackbar`). Vorher erschien
  sie beim nächsten Öffnen erneut.

**Warum:** System ([ADR-0038](decisions/0038-delight-trigger-system.md)), Overlay
([ADR-0039](decisions/0039-delight-overlay.md)) und Schalter
([ADR-0040](decisions/0040-app-einstellungen-datastore.md)) waren fertig, die Produkt-Registry
aber leer.

**Auswirkung:** Eine 180, eine Waschmaschine oder ein Rentnerdreieck lösen die Feier aus und
halten die Kontrollpause, bis die Feier endet. Abschaltbar über „Feier-Animationen".
Room-Schema unverändert, rein lokal, kein Netz.

**Tests:** `ProductDelightTriggersTest` (13: 180 positiv/negativ und in allen Modi,
Waschmaschine und Rentnerdreieck mit Positiv-/Negativfällen — u.a. 20/20/20, 19/19/19, Miss,
zwei Darts, Bust, Checkout mit drei Darts, Mischung beider Muster —, Priorität 180 vor
Mustern, Animation und Text-Schlüssel, `ALL` mit genau drei eindeutigen IDs, gewöhnliche
Aufnahmen lösen nichts aus). `GameViewModelDelightTest`: Der Test „Default-Registry löst
nichts aus" ist ersetzt durch 4 Integrationstests mit der Default-Registry (180 in X01 →
`CONFETTI`, Waschmaschine in Count Up → `SPIN`, Bust mit 20/5/1 → kein Event, gewöhnliche
Aufnahme → kein Event). Gesamt **1082 grün** (Debug-Unit-Tests), Lint ohne neue Warnungen.

**Umsetzungsnotiz:** `GameViewModelTurnReviewHardeningTest` warf im Undo-Test zufällig
20/20/5, also eine Waschmaschine. Die Feier hielt dann die Kontrollpause. Der dritte Dart ist
jetzt 19, damit der Test weiter nur die Pause prüft. Ein Lauf schlug einmal mit
`UncaughtExceptionsBeforeTest` (Room Invalidation Tracker, `CountUpViewModelTurnReviewTest`)
fehl. Im Wiederholungslauf war alles grün; die Ursache liegt nicht in dieser Änderung.

### Phase 6 — Weitere Trigger: Madhouse, Bull-Finish, Ton

Drei weitere Produkt-Trigger, ein präzisiertes Muster und das Rezept für künftige Trigger.
Phase 6 ist damit abgeschlossen. Entscheidungen in
[ADR-0042](decisions/0042-weitere-trigger-madhouse-bull-ton.md).

**Was:**
- **Neue Trigger** in `ProductDelightTriggers` (alle `GENERIC`, Bust feiert nie):
  `MADHOUSE` (ID `madhouse`, Priorität 80: nur X01, Checkout mit letztem Dart Doppel 1 —
  Review PR #56: in Shanghai/Killer ist ein D1 zum Leg-Ende kein Madhouse; Bull-Finish bleibt
  dagegen bewusst modusübergreifend, z.B. Cricket-Leg-Gewinn mit Doppel-Bull),
  `BULL_FINISH` (ID `bull_finish`, 70: Checkout mit letztem Dart Doppel-Bull — Single-Bull zählt
  bewusst nicht) und `TON` (ID `ton`, 10: nur X01, gewertete Summe ab 100, Dart-Anzahl egal).
  Pure Bedingungen `isMadhouse`, `isBullFinish`, `isTon`; neue Prioritätskonstanten
  `PRIORITY_MADHOUSE`, `PRIORITY_BULL_FINISH`, `PRIORITY_TON` sowie `TON_MIN_SCORE`.
- **Texte:** Schlüssel `DelightTextKeys.MADHOUSE`/`BULL_FINISH`/`TON` (`delight_madhouse`,
  `delight_bull`, `delight_ton`), Strings „Madhouse!" / „Doppel 1 – Nerven aus Stahl.",
  „Bull!" / „Mitten ins Schwarze – Bull-Finish.", „Ton!" / „Dreistellig. Sauber." und die
  Zweige in `delightTextResOrNull`.
- **Fix Waschmaschine/Rentnerdreieck (Review #55):** Alle Darts in der Segmentmenge und
  **mindestens zwei verschiedene Segmente**. 1/1/1, 5/5/5, 7/7/7 und 3/3/3 feiern nicht mehr;
  20/20/20 und 19/19/19 bleiben ausgeschlossen.
- **Rezept „Neuen Trigger hinzufügen"** (5 Schritte + Test-Wächter `DelightTextsTest`) in
  ADR-0042; KDoc in `DelightTextKeys`/`ProductDelightTriggers` verweist darauf. Update-Notizen
  in ADR-0006, ADR-0038 und ADR-0041.

**Warum:** ADR-0006 nennt Madhaus, Bull und Ton als nächste Trigger; das Rezept war über
mehrere Dateien verstreut. Drei Darts auf derselben Zahl sind kein Muster.

**Auswirkung:** In X01 feiert jede Aufnahme ab 100 (sofern nichts Spezielleres passt:
T20/T20/S5 = 125 ist eine Waschmaschine, T20/T20/T20 eine 180). Madhouse und Bull-Finish
feiern beim Checkout über dem Sieg-Panel. Abschaltbar über „Feier-Animationen". Room-Schema
unverändert, rein lokal, kein Netz.

**Tests:** `ProductDelightTriggersTest` (25): Madhouse (D1-Checkout mit 1–3 Darts; D1 ohne
Checkout, anderes Doppel, D1 nicht zuletzt, S1/T1, Bust, D1-Checkout in Shanghai/Killer),
Bull-Finish (D-Bull-Checkout, auch 170 und in Cricket; Single-Bull-Checkout auch als
Cricket-Leg-Gewinn, D-Bull ohne Checkout, Bust), Ton (100, 140, zwei
Darts, Checkout; 99, Bust, gewertet statt roh, alle Nicht-X01-Modi), Kollisionen (180 > Ton,
Muster > Ton, Madhouse > Waschmaschine, Madhouse > Ton bei 122), vollständiges
Prioritätsschema, Darstellung und `ALL`; Muster-Negativfälle um 1/1/1, 5/5/5, 7/7/7, 3/3/3
ergänzt. `DelightTextsTest`: Texte der neuen Schlüssel. `GameViewModelDelightTest`: Madhouse-
Checkout in X01 → `GENERIC` mit `delight_madhouse`, Ton in X01, 100 in Count Up → keine Feier.
Gesamt **1097 grün** (Debug-Unit-Tests), Lint ohne neue Warnungen.

**Umsetzungsnotiz:** Die Spielablauf-Tests unter `ui/game/` (u.a. `GameViewModelTest`, die
Hardening-Tests, `GameModeInfrastructureTest`, `Shanghai`-/`CountUpViewModelTurnReviewTest`,
`KillerViewModelTest`) bauen das `GameViewModel` jetzt explizit mit `DelightRegistry.EMPTY`;
sonst hielte z.B. die Ton dort unbemerkt die Kontrollpause. Die Annahme „Madhouse und Ton
schließen sich aus" stimmt nicht (T20/T20/D1 = 122); Madhouse gewinnt per Priorität. Der
Flake-Eintrag im BACKLOG ist um die Beobachtung aus PR #55 ergänzt.

### 2026-12-07 — Schlanker Workflow (ADR-0043)
Arbeitsmodell in `CLAUDE.md` gekürzt: Pakete statt Einzelpunkte, kein Designer-Agent,
ein Review-Durchgang (nur Critical blockiert), Doku-Minimum, Squash-Merge. `builder`/`reviewer`
gestrafft, `designer` entfernt.

### Phase 7 — Firebase-Einbindung, Google-Login, Konto-Screen, Konto ↔ Profil

**Was/Warum:** Firebase Auth + Firestore (BoM 34.19.0, kein Analytics/Crashlytics) und Google-Login
per Credential Manager; neuer Konto-Screen (Einstellungen › „Online (optional)") mit Login,
Logout, „Konto löschen" und Auswahl „mein Profil" (Anzeigename = Name des lokalen Spielers).
**Auswirkung:** Strikt opt-in und lazy — `FirebaseInitProvider` entfernt, Firebase startet erst
nach aktivem Login; Room-Schema unverändert. Entscheidungen in [ADR-0044](decisions/0044-online-schicht-umsetzung.md).
**Umsetzungsnotiz:** Paket `online/` hinter Interfaces, Tests mit Fakes; BoM 35 / `googleid` 1.2
scheitern an Kotlin-2.4-Metadaten (Projekt: Kotlin 2.2.10).

### Phase 7 — Firestore-Grundgerüst + Freunde

**Was/Warum:** Nutzer-Dokumente (`users` privat, `profiles` öffentlich) mit transaktional
reserviertem 8-stelligem Freundescode, geschrieben nach Login/Profilwechsel; Freunde per Code
(Anfrage senden, annehmen, ablehnen, zurückziehen, entfernen) und neuer Freunde-Screen (Konto ›
„Freunde"). Echter `CloudDataCleaner`; strikte `firestore.rules` im Repo ([ADR-0045](decisions/0045-firestore-datenmodell-freunde.md)).
**Auswirkung:** Weiter lazy — Firestore startet erst mit Konto; offline klare Meldung statt Hänger.
Rules muss Tom in der Console veröffentlichen ([FIREBASE](FIREBASE.md#security-rules-veröffentlichen)).

### Phase 7 — Stats-Upload + Leaderboard

**Was/Warum:** Konto-Schalter „Statistik teilen" (Default aus) lädt X01-3DA, Legs, Checkout-Quote
und First-9 nach `leaderboard/{uid}` (beim Einschalten, beim Öffnen der Bestenliste, still nach
jedem X01-Match); neue Bestenliste „Alle"/„Freunde" ab 10 Legs ([ADR-0046](decisions/0046-leaderboard-stats-upload.md)).
**Auswirkung:** Ohne Konto/Schalter kein Netz; Ausschalten und Konto löschen entfernen den Eintrag.
Tom muss Rules neu veröffentlichen und den Composite-Index anlegen ([FIREBASE](FIREBASE.md#security-rules-veröffentlichen)).

### Phase 7 — AdMob nur im Online-Modus + Datenschutz-Doku

**Was/Warum:** Adaptives AdMob-Banner (play-services-ads 25.5.0, UMP 4.0.0) nur auf Bestenliste und
Freunde; UMP-Consent vor der ersten Anfrage, Konto › „Datenschutz-Einstellungen (Werbung)"; Googles
Test-IDs zentral in `app/build.gradle.kts` ([ADR-0047](decisions/0047-admob-nur-online.md)).
**Auswirkung:** Gate `OnlineAds` — ohne Konto + Online-Screen weder UMP noch SDK; Fehler = keine Werbung.
Neu: [PRIVACY.md](PRIVACY.md) (Datenschutzerklärung-Entwurf + Data-Safety-Tabelle).

### 2026-12-09 — Konsolen-Einrichtung + echte AdMob-IDs
Firestore-Rules veröffentlicht, Leaderboard-Index angelegt, Analytics-Verknüpfung getrennt,
API-Key auf Android-App (Debug- + Release-SHA-1) beschränkt, Release-SHA in Firebase. AdMob-App
„TomsDarts" + Banner-Anzeigenblock angelegt; Release-Builds nutzen die echten IDs, Debug-Builds
weiter Googles Test-IDs (`app/build.gradle.kts`).

### 2026-12-09 — Info-Seite auf Vercel
Statische Seite unter `site/` (Start, Datenschutzerklärung, Konto löschen, Impressum), ohne
Cookies, externe Schriften, Skripte oder Tracking; gehostet als https://tomsdarts.vercel.app.
`docs/PRIVACY.md` mit echten Angaben gefüllt und auf die Seite verwiesen.

### 2026-12-09 — Release-Vorbereitung (Play Store)
Eigenes Launcher-Icon (Adaptive Icon: Dartscheibe + Dart als Vektor, Monochrom-Ebene für Themed
Icons; Bitmap-Mipmaps entfernt, da minSdk 26) und Store-Grafiken in `store/` aus einer Quelle
(`store/src/build_assets.py`). Release-Signierung liest den Upload-Keystore aus Gradle-Properties
bzw. Umgebungsvariablen (sonst unsigniert); versionName `1.0.0`. Neu: [RELEASE.md](RELEASE.md).

### 2026-12-09 — Fix: Freunde/Bestenliste laden beim Betreten neu
Die Activity-weiten ViewModels luden nur einmal pro Prozess; wer „Freunde" vor „Mein Profil" öffnete,
sah bis zum Neustart „wähle zuerst ein Profil". Jetzt lädt jedes Betreten neu (`onScreenEntered()`;
geladene Liste bleibt dabei stehen, sonst „Laden"), die Bestenliste lädt dabei wieder still hoch.
Konto-Text verspricht keine Online-Spiele mehr (zurückgestellt, BACKLOG).
