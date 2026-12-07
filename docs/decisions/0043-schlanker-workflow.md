# 0043 — Schlanker Workflow

**Status:** Akzeptiert (löst die Ablauf-Details aus CLAUDE.md vor 2026-12 ab)

## Kontext
Der bisherige Ablauf (je Roadmap-Punkt ein PR, Designer-Schritt bei UI, Review bis zur
Approval inkl. Warnings, ausführliche CHANGELOG-Notizen plus ADR fast je Punkt) war gründlich,
aber langsam: Phase 6 brauchte fünf PRs mit mehreren Review-Runden; der CHANGELOG ist auf
über 2 000 Zeilen gewachsen. Tom will schneller mehr schaffen.

## Entscheidung
- **Pakete:** zusammenhängende Roadmap-Punkte werden in einem Builder-Auftrag/PR gebündelt.
- **Kein Designer-Agent mehr:** UI folgt den bestehenden Compose-/Material-Mustern.
- **Ein Review-Durchgang, max. eine Fix-Runde:** nur Critical blockiert; billige Warnings
  werden mitgenommen, der Rest wandert als Einzeiler ins BACKLOG. Nach der Fix-Runde prüft der
  Reviewer nur die Critical-Fixes nach; bleibt ein Critical offen, wird an Tom berichtet.
- **Direkt-Merge ohne Review** für reine Doku-PRs, Agent-/Tooling-Konfig und triviale Fixes ohne
  Verhaltensänderung. Dependencies, Manifest, Security Rules und Room-Schema immer mit Review.
- **Doku-Minimum:** ein kompakter CHANGELOG-Eintrag pro PR; ADRs nur bei echten Architektur-
  oder Produktentscheidungen, kurz gehalten.
- **Squash-Merge**, wenige sinnvolle Commits statt strikt atomarer.
- `./gradlew test lint` einmal vor dem PR.

## Konsequenzen
+ Deutlich weniger Runden und Kontext pro Feature.
− Weniger Detail-Doku je Änderung; Begründungen stehen im PR und in kurzen ADRs.
− Warnings können liegen bleiben → BACKLOG regelmäßig sichten.
