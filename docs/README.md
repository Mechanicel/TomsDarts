# TomsDarts — Doku-Wegweiser

Diese `docs/`-Ablage ist nach Belang aufgeteilt. Was liegt wo:

| Datei | Inhalt |
|---|---|
| [ROADMAP.md](ROADMAP.md) | Die atomare Bau-Checkliste (Setup + Phasen 1–7 + Release, `[ ]`/`[x]`, je Punkt Einzeiler + Link) — der **Taktgeber** für den Bau |
| [BACKLOG.md](BACKLOG.md) | Backlog / spätere Ideen, offene Produktentscheidungen, zurückgestellte Punkte |
| [FIREBASE.md](FIREBASE.md) | Konzept der optionalen Firebase-/Online-Schicht (Login, Online-Multiplayer, Leaderboards, Freunde, AdMob-Werbung) — Grundsatz in ADR-0023 |
| [CHANGELOG.md](CHANGELOG.md) | Chronologisches Änderungslog (ab ADR-0043 ein kompakter Eintrag pro PR; ältere ausführliche Umsetzungsnotizen bleiben) |
| [decisions/](decisions/README.md) | Architektur-Entscheidungen (ADRs) — ein Eintrag je bewusster Design-Entscheidung, mit Index |
| [RELEASE.md](RELEASE.md) / [`../store/`](../store/) | Play-Store-Release: Signierung + `bundleRelease`, Store-Texte, vorbereitete Play-Console-Antworten; App-Icon-Quelle und Store-Grafiken |
| [PRIVACY.md](PRIVACY.md) / [`../site/`](../site/) | Datenschutzerklärung (Markdown-Fassung + Antworten fürs Play-Formular „Datensicherheit") bzw. die öffentliche Info-Seite auf https://tomsdarts.vercel.app (Datenschutz, Konto löschen, Impressum) |
| [CHECKLISTE.md](CHECKLISTE.md) | Pointer-Stub auf diese Datei + ROADMAP (hält Alt-Links am Leben; abgelöst) |

## Zur Arbeitsweise

Der Orchestrator (CLI-Session) arbeitet [ROADMAP.md](ROADMAP.md) in Paketen ab: `builder`
baut Code + Tests + knappe Doku, `reviewer` prüft jeden Code-PR in einem Durchgang, nur
Critical-Findings blockieren den Merge. Details in [`../CLAUDE.md`](../CLAUDE.md) und
[ADR-0043](decisions/0043-schlanker-workflow.md).
