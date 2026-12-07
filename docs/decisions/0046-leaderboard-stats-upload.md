# 0046 — Leaderboard: selbst gemeldeter Stats-Upload, Mindest-Legs, Freunde per ID

**Status:** Akzeptiert

## Kontext
ADR-0044 legt die Metrik fest (X01-3-Dart-Average mit Mindestanzahl Legs, Checkout-Quote nur
angezeigt, keine Cloud Functions). Offen waren Speicherort, Upload-Zeitpunkte, Schwelle,
Freunde-Abfrage und wie weit man den Werten vertraut.

## Entscheidung
- **`leaderboard/{uid}`** (öffentlich für Angemeldete lesbar/abfragbar, nur Eigentümer schreibt):
  `displayName`, `x01ThreeDartAverage`, `x01Legs`, `checkoutRate`, `first9Average`, `updatedAt`.
  Werte kommen aus `computeX01Metrics` (ADR-0035) des verknüpften Spielers; `x01Legs` = beendete
  X01-Legs. Rules prüfen nur Typen/Bereiche (3DA 0..180, Legs ≥ 0, Quote 0..1, Name 1–60,
  `updatedAt == request.time`).
- **Selbst gemeldet:** Ohne Server-Logik ist Cheaten nicht verhinderbar; Anti-Cheat ist bewusst
  außen vor (BACKLOG). Der Screen weist darauf hin.
- **Mindest-Legs `LEADERBOARD_MIN_LEGS = 10`**, Top 100 per Query `x01Legs >= 10`
  orderBy `x01ThreeDartAverage desc`, `x01Legs desc` (Composite-Index, beide absteigend, in
  `firestore.indexes.json`).
- **Opt-in-Schalter „Statistik teilen"** (Konto-Screen, Default aus, lokal im Konto-DataStore als
  Menge der UIDs, für die geteilt wird). Upload: beim Einschalten, beim Öffnen des Leaderboards und nach jedem beendeten X01-Match
  (still im App-Scope, Fehler verschluckt). Ohne Konto/Schalter kein Netz. Ausschalten löscht den
  Eintrag zuerst (scheitert es, bleibt der Schalter an); Konto löschen löscht ihn ebenfalls —
  unter demselben Mutex wie der Upload, damit ein laufender Auto-Upload ihn nicht neu anlegt.
  Logout lässt Eintrag und Schalter für dieselbe UID stehen (kein Netz beim Logout).
- **Freunde-Ansicht:** Freundes-UIDs + eigene UID, per `documentId in [...]` in Blöcken à 10
  geladen und lokal gerankt; Freunde unter der Schwelle erscheinen ausgegraut ohne Platz.

## Konsequenzen
+ Keine Functions, kleine Lesekosten (eine Query bzw. ⌈n/10⌉ Queries).
− Werte manipulierbar; Upload nach Match kann eine spätere Undo-Korrektur erst beim nächsten
  Trigger nachziehen. Index muss Tom einmal anlegen (Console-Link aus der Fehlermeldung oder
  `firebase deploy --only firestore:indexes`).
