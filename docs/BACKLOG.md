# TomsDarts — Backlog / spätere Ideen

> Zurückgestellte Ideen, offene Produktentscheidungen und bewusst nicht jetzt
> umgesetzte Punkte. Die aktive Bau-Reihenfolge steht in [ROADMAP.md](ROADMAP.md),
> bewusste Entscheidungen in den [ADRs](decisions/README.md).

- **Engine-/Mapping-Schicht für Spielmodi (Orientierung für X01- und Engine-Aufgaben):**
  Die spätere Spiel-Engine muss das pure Domänen-Konfig `GameConfig` + `GameMode.key`
  mit der Persistenz (`Match`-Entity inkl. `modusTyp`/`modeType`, `Turn`/`Throw`)
  zusammenführen — eine Mapping-Schicht (Domäne ↔ Room). Außerdem liegt die
  Aufnahme-Bündelung (3 Darts) und das **Bust-Revert** (Verwerfen der Aufnahme-Darts)
  in der Engine, nicht in der `GameMode`-Strategie (siehe
  [ADR-0013](decisions/0013-spielmodi-domaenenlogik.md)). Auch die in Phase 1
  zurückgestellte Wert-Plausibilität der Wurfdaten (siehe Backlog-Punkt „Keine
  Wert-Plausibilität auf DB-Ebene") kann hier über `Dart.isValid` greifen.
- **Engine validiert Darts/Config (`X01Mode` vertraut auf valide Eingaben):**
  `X01Mode` enthält bewusst keine Eingabe-Guards (Validierung = Sache der späteren
  Engine / Produktentscheidung). Konkret nicht abgesichert (per Test als IST-Verhalten
  dokumentiert): (1) `initialState` hat keinen Guard gegen `startScore <= 0`;
  (2) `applyDart` konsultiert `Dart.isValid` nicht — physikalisch unmögliche Würfe
  (z.B. Triple-Bull, Segment > 20) werden über `dart.value` verrechnet; (3) negativer
  `dart.value` erhöht den Rest. Die aufrufende Engine sollte Darts/Config validieren
  (z.B. über `Dart.isValid` + Config-Validierung), bevor sie an die Strategie gehen.
  Hängt mit dem Backlog-Punkt „Engine-/Mapping-Schicht für Spielmodi" zusammen.
- **`Player.name` ohne Constraints:** Aktuell wird weder Leer-Name noch
  Eindeutigkeit erzwungen (kein `@NonNull`-Check über Kotlin hinaus, kein
  Unique-Index). Ob doppelte/leere Spielernamen erlaubt sein sollen, ist eine
  spätere Produktentscheidung (ggf. Unique-Index + Validierung in der UI).
- ~~**Spieler mit Match-Historie nicht löschbar (RESTRICT-FK):** Spieler können nicht
  gelöscht werden, solange sie an irgendeinem Match teilgenommen haben.
  `MatchPlayer.playerId` hat `onDelete = ForeignKey.RESTRICT` (siehe
  [ADR-0008](decisions/0008-datenmodell-entscheidungen.md)). `ProfileViewModel.deletePlayer`
  scheitert dadurch still in der Coroutine. Die Produktentscheidung (CASCADE vs. SET_NULL
  vs. RESTRICT + Fehlermeldung an den Nutzer) fällt erst, wenn dieser Slot im Roadmap
  dran ist. **per Geräte-Test (S25) erneut bestätigt; jetzt als ROADMAP-Aufgabe im Abschnitt
  ‚Bugfixes / Robustheit' geführt** (siehe [ROADMAP](ROADMAP.md#bugfixes--robustheit) und [CHANGELOG](CHANGELOG.md#geräte-test-phase-3-s25)).~~
  **(erledigt — Bugfixes / Robustheit):** Produktentscheidung SET_NULL umgesetzt — gelöschte
  Spieler werden anonymisiert, komplette Match-Historie bleibt erhalten. Siehe
  [ADR-0020](decisions/0020-spieler-loeschen-set-null.md) + [CHANGELOG-Update](CHANGELOG.md#spieler-mit-match-historie-loeschbar-machen-set_null-anonymisierung).
- ~~**`PlayerDao` hat kein `delete()`:** Das Spieler-Löschen fehlt im DAO; SET_NULL/
  RESTRICT-Verhalten wurde in den Tests deshalb über direktes SQL ausgelöst.~~
  **(erledigt — Phase 1 / „Repository-Schicht")**: `PlayerDao` hat nun `delete`
  (und `update` + `observeAll`), `PlayerRepository.deletePlayer` reicht es durch.
  Hinweis: Die bestehenden FK-Constraint-Tests aus „Entities + DAOs" lösen das
  Lösch-Verhalten weiterhin über rohes SQL aus; eine Umstellung auf `PlayerDao.delete`
  kann bei der Profilverwaltung (Phase 1) nachgezogen werden.
- ~~**`fallbackToDestructiveMigration()` (no-arg) ist deprecated:** In der genutzten
  Room-Version erzeugt der parameterlose Aufruf eine Deprecation-Warnung (kein
  Fehler). Später auf die parameterisierte Überladung umstellen.~~
  **(erledigt):** Der Aufruf wurde vollständig entfernt — `MIGRATION_1_2` ersetzt den
  Fallback. Migrationsfehler sind jetzt sichtbar statt stiller Datenverlust (siehe
  [ADR-0020](decisions/0020-spieler-loeschen-set-null.md)).
- **`AppContainer`/DB-Singleton ist unter Robolectric nur eingeschränkt testbar:**
  Das file-basierte, prozessweite DB-Singleton führt bei mehreren Testmethoden zu
  „Illegal connection pointer". Für breitere Integrationstests später eine
  injizierbare/zurücksetzbare DB-Instanz vorsehen (Produktionscode-Änderung, kein
  Tester-Thema).
- **Keine Wert-Plausibilität auf DB-Ebene (keine CHECK-Constraints):** Die DB erzwingt
  keine fachliche Gültigkeit der Wurfdaten — z. B. `multiplier` außerhalb 1–3, `segment`
  außerhalb {0, 1–20, 25}, `value ≠ segment * multiplier` oder negative Scores werden
  **nicht** verhindert. Diese Plausibilität soll später in der Spiel-/Score-Logik
  (Phase 2) geprüft werden.
- **Undo-Snackbar nach Löschen (zurückgestellt):** Beim Löschen eines Spielers war eine
  Undo-Snackbar als Komfort-Funktion angedacht (Design-Entscheidung D), wurde aber bewusst
  auf den Backlog geschoben. Aktuell ist Löschen direkt + Bestätigungsdialog, kein Undo.
- **Hinweis/Behandlung doppelter Spielernamen (zurückgestellt):** Beim Anlegen/Bearbeiten
  wird derzeit kein Hinweis bei doppeltem Namen gezeigt (Design-Entscheidung E, zurückgestellt).
  Hängt mit dem bestehenden Backlog-Punkt „`Player.name` ohne Constraints" zusammen.
- **`PluralsCandidate`-Lint-Warnungen am Ziffernblock:** 4 Warnungen für
  contentDescription-Strings mit „%d Punkte" (Singular/Plural grammatikalisch
  sauberer über `<plurals>`). Rein kosmetisch, Build/Lint bleiben grün — bei
  Gelegenheit auf `<plurals>` umstellen.
- **Ziffernblock-UI nicht auf echtem Gerät verifiziert:** Die Compose-UI des
  Eingabe-Ziffernblocks (`DartKeypad`) wurde nur kompiliert + über `@Preview`
  geprüft und die Logik (`DartInputState`/Labels) per JUnit getestet — keine
  Instrumentationstests (kein Emulator/Gerät in der Bau-Umgebung). Offen: Keypad
  auf dem echten Gerät (S25) sichten und/oder Compose-UI-Instrumentationstests
  (`connectedAndroidTest`) ergänzen — deckt sich mit der Roadmap-Zeile „Auf echtem
  Gerät (S25) testen".
- **Profil-UI nicht auf echtem Gerät verifiziert:** Die Compose-UI der Profilverwaltung
  wurde nur kompiliert + über `@Preview` und ViewModel-Logik getestet — es gibt keinen
  Emulator/kein Gerät in der Bau-Umgebung, daher keine Instrumentationstests. Offen:
  Profil-UI auf dem echten Gerät (S25) sichten und/oder Compose-UI-Instrumentationstests
  (`connectedAndroidTest`) ergänzen, sobald ein Gerät/Emulator bereitsteht (deckt sich mit
  der Roadmap-Zeile „Auf echtem Gerät (S25) testen").
- ~~**`dartsUsed` schließt Bust-Darts ein (IST):** Pro Aufnahme werden alle real
  geworfenen Darts persistiert — auch die einer Bust-Aufnahme. Ob für Statistik/Average
  „nur gewertete Darts" zählen sollen, ist eine **Produkt-Entscheidung** (ggf. eigene
  Kennzahl/Filter statt Änderung der Roh-Persistenz).~~
  **(entschieden — Phase 5 / Kennzahlen):** Bust-Darts zählen in den Analytics-Kennzahlen
  als geworfene Darts mit 0 Punkten (PDC-/DartConnect-Konvention); die Roh-Persistenz
  bleibt unverändert. Siehe [ADR-0035](decisions/0035-analytics-kennzahlen-definitionen.md).
- **`GameUiState.Error` ohne Retry-Hook:** Das `GameViewModel` bietet aktuell keinen
  echten `retry()`; „Erneut versuchen" führt zurück zur Profilliste. Ein echter Retry
  (Init erneut versuchen, ohne den Screen zu verlassen) wäre später nachzuziehen —
  vgl. das `retryTrigger`-Muster im `ProfileViewModel`.
- ~~**`onNewLeg` bei `legsToWin = 1`:** „Neues Leg" legt ein weiteres Leg im bereits
  abgeschlossenen Match an (öffnet das Match nicht wieder). Für einen echten Match-Flow
  (mehrere Legs/Sets, „Best of X") muss das mit der Roadmap-Zeile „Zwei Spieler,
  Aufnahme-Wechsel, Legs/Sets" geschärft werden.~~
  **(überholt — Phase 2 / „Zwei Spieler, Aufnahme-Wechsel, Legs/Sets")**: Der echte
  Match-Flow ist umgesetzt — `MatchEngine` treibt Legs/Sets über `legsToWin`/`setsToWin`
  („Best of X"), `onNewLeg` legt das engine-intern rotierte nächste Leg an, Leg-/Match-Ende
  werden korrekt erkannt (`LegWon`/`MatchWon`).
- ~~**Rematch / „Neues Match" nach Match-Ende:**~~ **(erledigt — Phase 3 / Setup-Flow)**:
  Nach Match-Ende kann man über „Zurück" zur Profil-Auswahl zurückkehren, erneut Spieler
  selektieren und durch den neuen Setup-Screen (Profil → Setup → frisches Match) ein neues
  Match starten. **per Geräte-Test (S25) bestätigt** (siehe [CHANGELOG](CHANGELOG.md#geräte-test-phase-3-s25)).
- **Game-Screen nicht auf echtem Gerät verifiziert:** Der Spiel-Bildschirm
  (`GameScreen`) wurde nur kompiliert + über `@Preview` (6) und die VM-/Engine-Logik
  per JUnit/Robolectric getestet — keine Instrumentationstests (kein Emulator/Gerät in
  der Bau-Umgebung). On-Device-Sichtung (S25) steht aus — deckt sich mit der
  Roadmap-Zeile „Auf echtem Gerät (S25) testen".
- **`dartsUsed`-Mehrspieler-Semantik (offene Produktentscheidung):** Im Mehrspieler-Flow
  zählt `dartsUsed` (in `LegWon`/`MatchWon`) die Darts **des Gewinners im Gewinn-Leg**
  (per-Spieler-Zähler, **inkl. Bust-Darts des Gewinners**) — per Test als IST-Verhalten
  dokumentiert. Ob die finale Statistik/Average „nur gewertete Darts" bzw. eine andere
  Bezugsgröße nutzen soll, ist eine **Produktentscheidung** (vgl. den verwandten Backlog-
  Punkt „`dartsUsed` schließt Bust-Darts ein").
- **Set-Übergänge (`setsToWin > 1`) im App-Flow nicht erreichbar:** Die `MatchEngine`
  unterstützt Sets, aber die App läuft mit fester Konfig `setsToWin=1` (Best of 3 Legs,
  1 Set). Echte Set-Übergänge sind über die UI erst erreichbar, sobald der
  **Phase-3-Setup-Screen** die Legs-/Sets-Anzahl konfigurierbar macht. Engine-seitig sind
  Set-Übergänge per `MatchEngine`-Tests abgedeckt.
- **`GameUiState.Error` ohne fehlerinjizierendes Repo nicht testbar:** Der `Error`-Zweig
  des `GameViewModel` lässt sich mit dem realen (In-Memory-)`MatchRepository` nicht gezielt
  auslösen; für eine Abdeckung bräuchte es ein fehlerinjizierendes Fake-/Stub-Repository
  (zusammen mit dem fehlenden echten Retry-Hook, siehe „`GameUiState.Error` ohne
  Retry-Hook").
- **Mehrspieler-UI nicht auf echtem Gerät verifiziert:** Die Compose-UI des Mehrspieler-
  Spiels (`GameScreen`, `MatchScoreboard`/`PlayerScoreCard`, `LegWon`/`MatchWon`-Panels)
  und der **Profil-Auswahlmodus** (CAB, FAB „Match starten", Auswahl-`PlayerListItem`)
  wurden nur kompiliert + über `@Preview` und VM-/Engine-Logik (JUnit/Robolectric)
  getestet — keine Instrumentationstests (kein Emulator/Gerät in der Bau-Umgebung).
  On-Device-Sichtung (S25) steht aus — deckt sich mit der Roadmap-Zeile „Auf echtem
  Gerät (S25) testen".
- **Setup-Screen-UI nicht auf echtem Gerät verifiziert:** Die Compose-UI des
  Setup-Screens (`SetupScreen`, auswählbare Startpunkt-Karten + Double-Out-Switch,
  Teilnehmerverwaltung mit ↑/↓/✕-Buttons, Tap-Selektion / Toggle-Interaktion,
  Selected-State, `BackHandler`, `rememberSaveable`-Persistence) wurde nur kompiliert
  + via `@Preview` getestet; die Logik (Konstanten `START_SCORES`/`DEFAULT_DOUBLE_OUT`/
  `MIN_MATCH_PLAYERS`, Wiring über Factory für alle Werte, `SetupViewModel` + Reducer)
  per JUnit/Robolectric (`GameViewModelDoubleOutWiringTest`, `GameViewModelLegsSetsWiringTest`,
  `SetupScreenConstantsTest`, `SetupParticipantsTest`, `SetupViewModelTest`); keine
  Instrumentationstests (kein Gerät/Emulator in der Bau-Umgebung). Konkret: Setup-UI-
  Interaktionen (Tap Karten, Toggle Switch, Reorder-/Remove-Buttons) nur kompiliert +
  Previews, keine UI-Interaktionstests. On-Device-Sichtung (S25) steht aus — deckt sich
  mit der Roadmap-Zeile „Auf echtem Gerät (S25) testen". Einsortiert als Test-Lücke zu
  Phase 3 Validation.
- **Modus-Auswahl im Setup-Screen (Infrastruktur erledigt, Auswahl wird sichtbar mit Cricket):** 
  **Vorbedingung:** mindestens ein zweiter `GameMode` muss existieren (heute nur `X01Mode`), 
  sonst ist die Auswahl kosmetisch (eine Karte). 
  **Nötige Arbeit — weitgehend erledigt mit PR A (Phase 4 / Modus-Infrastruktur):** 
  (a) **Modus-Registry/Liste (`GameModeCatalog`)** verfügbarer Modi aufgebaut — `GameModeInfo`-Einträge, 
  nicht Instanzen, als Metadaten; (b) **Entkopplung des `GameViewModel<S>` von X01** — generisch 
  typisiert, injiziert mit `ModeUiAdapter<S>` für Board/Checkout; (c) **`modeKey: String` durch Setup→Game-Kette** 
  durchgereicht (`onConfirm` → `MainActivity` → `GameScreen` → `provideFactory`); 
  (d) **X01-spezifische Optionen konditional:** `StartScore`-/`DoubleOut`-Sections an 
  `catalog.modes[selectedMode].usesStartScore`/`usesDoubleOut` gebunden. 
  **Nächster Schritt:** Sobald Cricket (`GameModeInfo("Cricket", …)`) im Katalog steht 
  (PR B), wird die `ModeSection` im Setup automatisch sichtbar (`catalog.modes.size > 1`). 
  Siehe [ADR-0022](decisions/0022-modus-infrastruktur.md) (Gegner-Lesezugriff, Katalog, 
  UI-Abstraktion, 2-PR-Schnitt) + [CHANGELOG](CHANGELOG.md#phase-4--weitere-spielmodi).
- ~~**Undo nur innerhalb der laufenden Aufnahme (Device-Test S25 gefunden):** Der Undo-Button
  (`LegEngine.undoLastDart()`) nimmt nur Darts der **aktuellen, noch nicht abgeschlossenen**
  Aufnahme zurück. Sobald eine Aufnahme abgeschlossen ist (3. Dart geworfen, Bust erkannt,
  oder Spielerwechsel), ist sie persistiert und lässt sich **nicht mehr** korrigieren. 
  **Praktisches Szenario:** Rest 141, Werfer wirft T20/T20/20 → Rest 1 → erkannt als Bust 
  bei Double-Out. Ein Undo-Button nach der dritten Eingabe könnte den Spieler direkt in die
  abgeschlossene Aufnahme zurücknehmen und Darts zurücknehmen lassen — derzeit muss er zur
  Profil-Auswahl zurück und das Match neu starten.~~ **(erledigt — Bugfixes / Robustheit):**
  Undo funktioniert jetzt über Aufnahmen und Spielerwechsel hinweg (Replay-Ansatz,
  Leg-Grenze bleibt Undo-Grenze). Siehe [ADR-0021](decisions/0021-undo-cross-turn-replay.md)
  für die Entscheidungs-Detail und [CHANGELOG](CHANGELOG.md#undo-über-abgeschlossene-aufnahmenspielerwechsel-ermöglichen-cross-turn-undo-replay-ansatz)
  für Umsetzungsnotizen.
- **Cricket-Varianten und Feinschliff (bewusst zurückgestellt):** Mit der Standard-Cricket-Implementierung
  (Phase 4, PR B) kommen folgende Features/Verfeinerungen **bewusst nicht jetzt**, siehe
  [ADR-0024](decisions/0024-standard-cricket-katalog-modus.md#bewusst-zurückgestellt-backlog):
  - **Cut-Throat-Cricket-Variante:** Alternative Regelwerk, bei dem jeder Spieler gegen alle anderen
    spielt und Punkte = eigene Marks-Wert minus Gegner-Wert. Andere Gegner-Abhängigkeit, später nachzuziehen.
  - **„Totes Feld"-Dimming:** Visuelles Feedback (z. B. Feld dimmen/grau darstellen), wenn alle Spieler
    dieses Feld geschlossen haben — nur Kosmetik, keine Regelwerk-Änderung. Später nachzuziehen.
  - **1–14-Tasten im Cricket ausblenden/deaktivieren:** Der Keypad zeigt derzeit alle 20 Tasten +
    Bull/Miss. Cricket könnte die sinnlosen 1–14-Tasten deaktivieren oder ausblenden (UX-Verbesserung).
    Später nachzuziehen.
  - **Dedizierte Cricket-State-Persistenz nach App-Neustart:** Aktuell wird der Modus-State wie bei X01
    über die `LegEngine` geführt (Replay beim App-Neustart stellt den State wieder her). Eine explizite
    Cricket-Persistenz (z. B. Cricket-State-Snapshot in der DB) war nicht Teil dieser Aufgabe, kann
    bei späteren Performance-Optimierungen nachgezogen werden.
- **Around-the-Clock-Varianten (bewusst zurückgestellt):** Mit der Standard-Around-the-Clock-Implementierung
  (Phase 4) kommen folgende Varianten/Verfeinerungen **bewusst nicht jetzt**, siehe
  [ADR-0025](decisions/0025-around-the-clock-katalog-modus.md#bewusst-zurückgestellt-backlog):
  - **Bull-Finish-Variante:** Alternative Regelwerk (1 → 20 → Bull), bei dem nach allen Zahlen auch noch
    der Bull zu treffen ist als Abschlussfeld. Trifft ein Spieler nur 1–20, kann der nächste die Bull
    noch treffen und gewinnt. Später nachzuziehen.
  - **Advance-by-Multiplier-Variante:** Double/Triple der Zielzahl rücken um 2/3 Schritte vor statt immer 1.
    Ändert die taktische Komplexität; später nachzuziehen.
- **Shanghai-Varianten (bewusst zurückgestellt):** Mit der Standard-Shanghai-Implementierung (Phase 4, PR B)
  kommen folgende Varianten/Verfeinerungen **bewusst nicht jetzt**, siehe
  [ADR-0029](decisions/0029-shanghai-katalog-modus.md#bewusst-zurückgestellt-backlog):
  - **20-Runden-Variante:** Shanghai über 20 Ziele (statt 7) spielen, ähnlich einer Variante klassischer Darts.
    Ändert die Spieldauer erheblich; später nachzuziehen.
  - **Shanghai-Sieg-Anzeige:** Die Sieger-Karte im Playing-Scoreboard zeigt nach dem Shanghai bereits die
    nächste Runde, statt explizit das Wort „Shanghai!" zu zeigen (das LegWon-Panel selbst rendert kein
    Board). Design-Feinschliff, falls das Shanghai sichtbar bleiben soll; später nachzuziehen.
- **Gewertete Aufnahme-Summe je Modus in `LastTurnLine` (bewusst zurückgestellt):** Heute zeigt
  `LastTurnLine` die rohe Dart-Summe (Segment × Multiplier ohne Modus-Logik). Für Shanghai könnte sie
  die Punkt-Summe dieser Aufnahme zeigen (unter Beachtung der Zielzahl); Cricket zeigt L/S; Around the Clock
  zeigt Vorrückungen; Killer zeigt gewertete Treffer (rohe Summe ≠ `scored`, da Treffer auf Eliminierte
  wirkungslos sind). Dies ist ein generisches Refactoring über alle Modi, betrifft auch die Darstellung
  auf dem LegWon-Panel. Später nachzuziehen (siehe [ADR-0029](decisions/0029-shanghai-katalog-modus.md),
  [ADR-0030](decisions/0030-count-up-katalog-modus.md), [ADR-0032](decisions/0032-killer-sechster-katalog-modus.md)).
- ~~**Lokalisierte Modus-Labels + umbruchfähige Modus-Auswahl im Setup:** Mit 6 Modi im Katalog (X01, Cricket,
  Around the Clock, Shanghai, Count Up, Killer) wird die rohe `mode.key`-Anzeige im Setup eng — Umbruch entsteht
  bereits bei 3–4 Modi auf 360 dp Breite. **EXTREM DRINGEND nach Phase 4:** i18n-Keys für Modus-Namen statt des
  rohen `mode.key`, responsive Auswahl-UI (Scroll, Pagination oder Flex-Layout). Siehe [ADR-0029](decisions/0029-shanghai-katalog-modus.md),
  [ADR-0030](decisions/0030-count-up-katalog-modus.md#konsequenzen), [ADR-0032](decisions/0032-killer-sechster-katalog-modus.md#konsequenzen)
  (Backlog-Folge).~~ **(erledigt — Setup-Modus-Labels):** `mode_label_*`-Strings für alle sechs Modi
  (Fallback rohe Kennung), Modus-Auswahl als Raster mit 2 Spalten, ab 480 dp 3 (gleich breite, je Reihe
  gleich hohe Karten). Siehe [ADR-0033](decisions/0033-modus-auswahl-raster-setup.md) und
  [CHANGELOG](CHANGELOG.md#setup--lokalisierte-modus-labels--umbruchfähige-modus-auswahl).

### Killer-Modus (Phase 4) — Bewusst zurückgestellt

Die v1-Killer-Implementierung (PR B, erledigt) nutzt die in PR A aufgebaute Infrastruktur (ADR-0031)
mit folgendem Zuschnitt. Diese Punkte sind bewusst **nicht** in v1, sondern auf den BACKLOG:

- **`killerSeed`-Persistenz für künftiges Match-Resume:** v1 (PR B, umgesetzt) friert den Seed
  in `GameConfig` ein, persistiert ihn aber **nicht** in der `Match`-Entity. Für ein späteren
  Match-Resume (Spielstand speichern → später fortsetzen) muss der Seed in die `Match`-Entity und über
  `commitLegTransition` konsistent weitergegeben werden (wie die Setzreihenfolge heute). Später.

- **Teilnehmer-Cap oder Warnung bei >20 Spielern:** v1 dokumentiert zyklische Zahlen-Kollision ab
  `playerIndex ≥ 20` als IST-Verhalten (Index 20 kollidiert mit Sitzplatz 0, Index 21 mit Sitzplatz 1 —
  welche Zahl das konkret ist, hängt vom Seed ab). Das Setup hat heute keinen Cap für Spieleranzahl
  (nur `MIN_MATCH_PLAYERS=2` als Untergrenze) — 20+ Teilnehmer sind praktisch unwahrscheinlich, aber
  nicht technisch verhindert. **Produktentscheidung:** Entweder (A) Cap `MAX_KILLER_PLAYERS=20` in Killer-Modus erzwingen (Setup blockiert),
  oder (B) Informatives Dialog „Zahlen kollidieren, Spiel unspielbar" ab 20. Später. Siehe
  [ADR-0032 IST-Verhalten](decisions/0032-killer-sechster-katalog-modus.md#6-ist-verhalten-dokumentiert-nicht-gefixt).

- **Setup-Zahlwahl pro Teilnehmer:** v1 nutzt einen Seed in `GameConfig`, der die 20 Zielzahlen vorab
  mischt und Match-konstant einfriert. Produktentscheidung: Im Setup-Screen vor Match-Start könnten Spieler
  die Zahlen stattdessen individuell auswählen (UI: Slot-Grid mit 5–20 Zahlen je Spieler) — die Auswahl
  würde wie der Seed-Zufall vor Match-Start über `GameConfig` einfließen (kein Bezug zu `commitLegTransition`).
  Später nachzuziehen. Siehe [ADR-0032 Konsequenzen](decisions/0032-killer-sechster-katalog-modus.md#bewusst-zurückgestellt-backlog).

- **Konfigurierbare Leben:** v1 (umgesetzt) nutzt 3 Leben hartcodiert (`KillerState.LIVES=3`).
  Produktentscheidung: `gameConfig.killerLives: Int` (default 3) im Setup konfigurierbar. Später.

- **Letzte Aufnahme in Kontrollpause (Killer-Erweiterung):** ADR-0026 (Kontrollpause) zeigt heute die Darts
  der aktuellen Aufnahme. Bei Killer besonders wertvoll: Wer wurde getroffen? Kann als Erweiterung der
  Kontrollpause realisiert werden, **ohne** Killer-spezifischen Code (bloß AllWürfe + `scored=1`-Filter).
  Später. Siehe [ADR-0032 Konsequenzen](decisions/0032-killer-sechster-katalog-modus.md#bewusst-zurückgestellt-backlog).

- **Selbst-Treffer-Variante:** Killer mit Score-Ranking statt Leben-Ranking — würde eine weitere
  Vertragserweiterung `GameMode.legScore(state, opponents): Int` brauchen (Score = Leben - eigene Treffer
  oder ähnlich, abhängig von Gegner-Treffern). PR A-Infrastruktur hat das **nicht** umgesetzt, um PR B atomar
  zu halten. Mit `legScore` könnten Spieler mit positiver Gesamtbilanz gewinnen (Variante für Fortgeschrittene).
  Später nachzuziehen. Siehe [ADR-0032 Konsequenzen](decisions/0032-killer-sechster-katalog-modus.md#bewusst-zurückgestellt-backlog).

### Analytics-Screens (Phase 5) — Bewusst zurückgestellt

- **Dartboard-Heatmap:** Trefferverteilung als eingefärbte Scheibe statt Balkenliste — für eine
  spätere Delight-Phase (eigene Zeichenlogik, Barrierefreiheit über die Balkenliste als
  Alternative sicherstellen). Siehe [ADR-0037](decisions/0037-analytics-screens.md).
- **Schalter „Nur beendete":** Kennzahlen/Übersicht wahlweise nur über beendete Matches; heute
  zählen unbeendete Matches mit. Siehe [ADR-0037](decisions/0037-analytics-screens.md).
- **Vergleichstabelle Spieler im Match:** Kennzahlen aller Teilnehmer nebeneinander statt
  Abschnitten je Spieler (Match-Statistik). Siehe [ADR-0037](decisions/0037-analytics-screens.md).
- **Wurfmuster erweitern:** geordnete Sequenzen (Umschalter zu den Kombinationen),
  Übergangsmatrix und volle Erster-Dart-Verteilung sind berechnet (ADR-0036), werden im Abschnitt
  „Wurfmuster" aber bewusst nicht gezeigt. Siehe [ADR-0037](decisions/0037-analytics-screens.md).

### Test-Infrastruktur — bekannte Flakes

- **Flaky Test `GameModeInfrastructureTest.killerSeed_eingefroren_liefertInZweiViewModelsDieselbenZahlen`
  (`UncaughtExceptionsBeforeTest`, sporadisch, pre-existing):** Vermutete Ursache: Die
  `provideFactory_<modus>_wirftNicht_…`-Tests derselben Klasse konstruieren echte `GameViewModel`s,
  deren `init`-Coroutine gegen die Singleton-`TomsDartsDatabase` auf Rooms IO-Thread über das
  Testende hinaus läuft; die Ausnahme landet dann im nächsten Test. **Fix-Vorschlag:** diese Tests
  in `runTest` mit Abwarten eines Nicht-Loading-Zustands bzw. `ViewModelStore.clear()` härten oder
  die Factory-Auflösung ohne Konstruktion testen; den irreführenden Kommentar „kein echter
  AppContainer" korrigieren. **Diagnose:** Die Original-Exception steht als `Suppressed:` im
  Test-Report.
  **Opfer kann jede nachfolgende Testklasse sein:** Die Ausnahme schlägt im jeweils nächsten
  Test auf, nicht zwingend in `GameModeInfrastructureTest`. Beobachtet in PR #55 in
  `CountUpViewModelTurnReviewTest` mit „Illegal connection pointer" aus Rooms
  `InvalidationTracker`; im Wiederholungslauf grün.

### Firebase / Online (Phase 7) — offene Entscheidungen (Tom)

- **Support-Mail der Firebase-Authentication umstellen:** Im OAuth-Zustimmungsbildschirm ist
  vorläufig Toms private Adresse als Support-Mail hinterlegt; soll auf eine Projekt-Adresse
  wechseln, sobald eine existiert. Siehe [FIREBASE](FIREBASE.md#projekt-setup-firebase-console).
- **Google-Analytics-Verknüpfung auf Projektebene:** Das Firebase-Projekt `tomsdarts` ist noch mit
  Google Analytics verknüpft (kein SDK im Build). Widerspricht dem Grundsatz „kein Firebase
  Analytics" ([ADR-0023](decisions/0023-firebase-optionale-online-schicht.md)) — Entscheidung, ob
  die Verknüpfung getrennt wird, liegt bei Tom.
- **Online-Match zurückgestellt** ([ADR-0044](decisions/0044-online-schicht-umsetzung.md)), aus der Roadmap verschoben:
  - Online-Match: Datenmodell + Würfe-Sync-Protokoll → [FIREBASE](FIREBASE.md#features)
  - Online-Match: Lobby/Einladung (Freund einladen, beitreten) → [FIREBASE](FIREBASE.md#features)
  - Online-Match: Spiel-Screen-Anbindung (Remote-Würfe live) → [FIREBASE](FIREBASE.md#features)
  - Online-Match: Disconnect-/Wiedereinstiegs-Handling → [FIREBASE](FIREBASE.md#features)
  - Online-Match: AdMob-Banner im Online-Match-Screen (Platzierung `AdPlacement` erweitern) → [ADR-0047](decisions/0047-admob-nur-online.md)
- **Google-Login auf echtem Gerät prüfen:** Login, Logout und Konto löschen sind nur mit Fakes
  getestet; Credential-Manager-Flow (Debug-SHA in der Console) auf einem Gerät durchspielen.
  Siehe [ADR-0044](decisions/0044-online-schicht-umsetzung.md).
- **Firebase-Version anheben:** BoM 34.19.0 / `googleid` 1.1.1, weil neuere Versionen Kotlin-2.4-
  Metadaten haben; mit dem nächsten Kotlin-Update auf BoM 35.x / `googleid` 1.2.x gehen.
- **Freunde: Offline-Cache, Live-Updates, Rules-Tests** — Freundesliste lokal cachen, Snapshot-Listener statt „Aktualisieren", `firestore.rules` mit dem Emulator testen ([ADR-0045](decisions/0045-firestore-datenmodell-freunde.md)).
- **Freunde auf echtem Gerät mit zwei Konten durchspielen** (nach dem Veröffentlichen der Rules).
- **Leaderboard-Anti-Cheat:** Werte sind selbst gemeldet (ADR-0046); Plausibilitätsprüfung/Markierung bräuchte Server-Logik (Cloud Functions, Blaze).
- **Leaderboard: eigene Position außerhalb der Top 100** anzeigen (Zählabfrage) und weitere Ranglisten (First-9, Zeiträume).

### Delight-Overlay (Phase 6) — Bewusst zurückgestellt

- **Compose-UI-Test für das Feier-Overlay:** Tippen schließt die Feier, ein Button darunter
  bekommt keinen Klick, Zurück schließt nur die Feier. Host-seitig gibt es keine
  Compose-Test-Infrastruktur; abgesichert sind heute die puren Teile und Previews. Nachziehen
  als Instrumented-Test oder sobald Robolectric-Compose-Tests eingeführt werden. Siehe
  [ADR-0039](decisions/0039-delight-overlay.md).
- **Feier-Overlay nicht auf echtem Gerät verifiziert:** Animationen, Querformat, große Schrift,
  TalkBack-Ansage und Reduced Motion sind nur über Previews geprüft. Gerätetest mit den ersten
  Produkt-Triggern (jetzt fällig, siehe „Geräteprüfung der Feiern" unten). Siehe
  [ADR-0039](decisions/0039-delight-overlay.md).

### Produkt-Trigger (Phase 6) — Bewusst zurückgestellt

- **Geräteprüfung der Feiern:** Mit 180, Waschmaschine und Rentnerdreieck sind Feiern jetzt
  erstmals im Spiel sichtbar, dazu Madhouse, Bull-Finish und Ton (alle `GENERIC`,
  [ADR-0042](decisions/0042-weitere-trigger-madhouse-bull-ton.md)). Auf einem echten Gerät
  prüfen: alle Animationen und Texte, die Feier über dem Sieg-Panel bei Madhouse/Bull-Finish,
  Zusammenspiel mit der Kontrollpause (Weiter, Korrigieren, Sicherheitsnetz), Querformat, große
  Schrift, TalkBack, Reduced Motion und der Schalter „Feier-Animationen". Siehe
  [ADR-0041](decisions/0041-produkt-trigger-180-waschmaschine-rentnerdreieck.md),
  [ADR-0039](decisions/0039-delight-overlay.md).
- **Feier-Schalter je Trigger (mindestens Ton abschaltbar) bzw. dezentere Darstellung oder
  kürzere Dauer für Ton:** Die Ton feuert bei Hobbyspielern grob in 5–10 % der Aufnahmen, bei
  besseren Spielern in 15–25 %, und hält jedes Mal die Kontrollpause. Heute gibt es nur den
  globalen Schalter „Feier-Animationen". Siehe
  [ADR-0042](decisions/0042-weitere-trigger-madhouse-bull-ton.md).

### App-Einstellungen (Phase 6) — Bewusst zurückgestellt

- **Compose-UI-Test für den Einstellungs-Bildschirm:** Zeile schaltet als Ganzes um, TalkBack
  liest Titel, Beschreibung und Zustand als Einheit, Snackbar bei Schreibfehler. Host-seitig
  gibt es keine Compose-Test-Infrastruktur; abgesichert sind Repository, ViewModel und Previews.
  Siehe [ADR-0040](decisions/0040-app-einstellungen-datastore.md).
- **Einstellungs-Bildschirm nicht auf echtem Gerät verifiziert:** 320 dp, Schrift 200 %,
  Querformat, TalkBack und der System-Hinweis bei abgeschalteten Animationen sind nur über
  Previews geprüft. Siehe [ADR-0040](decisions/0040-app-einstellungen-datastore.md).
