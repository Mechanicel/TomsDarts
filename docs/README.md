# TomsDarts — Doku-Wegweiser

Diese `docs/`-Ablage ist nach Belang aufgeteilt. Was liegt wo:

| Datei | Inhalt |
|---|---|
| [ROADMAP.md](ROADMAP.md) | Die atomare Bau-Checkliste (Setup + Phasen 1–7, `[ ]`/`[x]`, je Punkt Einzeiler + Link) — der **Taktgeber** für den Bau |
| [BACKLOG.md](BACKLOG.md) | Backlog / spätere Ideen, offene Produktentscheidungen, zurückgestellte Punkte |
| [FIREBASE.md](FIREBASE.md) | Konzept der optionalen Firebase-/Online-Schicht (Login, Online-Multiplayer, Leaderboards, Freunde, AdMob-Werbung) — Grundsatz in ADR-0023 |
| [PRIVACY.md](PRIVACY.md) | Entwurf der Datenschutzerklärung (Offline-Kern ohne Datenerhebung, Online opt-in) + Antworten für das Play-Store-Formular „Datensicherheit" |
| [CHANGELOG.md](CHANGELOG.md) | Chronologisches Änderungslog (ab ADR-0043 ein kompakter Eintrag pro PR; ältere ausführliche Umsetzungsnotizen bleiben) |
| [decisions/](decisions/README.md) | Architektur-Entscheidungen (ADRs) — ein Eintrag je bewusster Design-Entscheidung, mit Index |
| [PRIVACY.md](PRIVACY.md) / [`../site/`](../site/) | Datenschutzerklärung (Markdown-Fassung) bzw. die öffentliche Info-Seite auf https://tomsdarts.vercel.app (Datenschutz, Konto löschen, Impressum) |
| [CHECKLISTE.md](CHECKLISTE.md) | Pointer-Stub auf diese Datei + ROADMAP (hält Alt-Links am Leben; abgelöst) |

## Zur Arbeitsweise

Der Orchestrator (CLI-Session) arbeitet [ROADMAP.md](ROADMAP.md) in Paketen ab: `builder`
baut Code + Tests + knappe Doku, `reviewer` prüft jeden Code-PR in einem Durchgang, nur
Critical-Findings blockieren den Merge. Details in [`../CLAUDE.md`](../CLAUDE.md) und
[ADR-0043](decisions/0043-schlanker-workflow.md).
