# 0045 — Firestore-Datenmodell: Nutzer, Freundescodes, Freunde (ohne Cloud Functions)

**Status:** Akzeptiert

## Kontext
Phase 7 braucht Nutzer-Dokumente und ein Freunde-System. Security Rules können keine Felder
filtern, und auf dem Spark-Tarif gibt es keine Cloud Functions — die Regeln allein müssen jede
Schreiboperation absichern. Das Skizzen-Modell in FIREBASE.md (`friendships/{userId}` als Map)
ließe sich so nicht beidseitig erzwingen.

## Entscheidung
- **`users/{uid}`** privat (nur Eigentümer): `displayName`, `friendCode`, `createdAt`, `updatedAt`.
- **`profiles/{uid}`** öffentliches Minimal-Profil (`displayName`, `friendCode`): für angemeldete
  Nutzer per Einzelabruf lesbar, nicht auflistbar.
- **`friendCodes/{code}`** → `{uid}`: 8 Zeichen aus `A–Z`/`2–9` ohne `0/O/1/I/L`, transaktional
  reserviert; `users`/`profiles` dürfen nur mit einem Code geschrieben werden, der dem Nutzer
  per `getAfter()` gehört. Der Code bleibt bei Umbenennung gleich.
- **`friendRequests/{from_to}`** (`from`, `to`, `createdAt`): nur der Absender legt an (nicht an
  sich selbst, nicht bei bestehender Freundschaft oder Gegenanfrage); beide Seiten dürfen löschen.
- **`friendships/{uidA_uidB}`** (sortiertes Paar, `members`-Array): nur der Empfänger einer
  offenen Anfrage legt an (in einer Transaktion mit dem Löschen der Anfrage); jedes Mitglied darf
  löschen — Entfernen wirkt dadurch für beide Seiten.
- Gegenanfrage beim Senden → wird direkt angenommen. Namen werden aus `profiles` aufgelöst
  (keine kopierten Namen, die veralten).
- Client: Lesen nur vom Server, Schreiben nur per Transaktion, Speicher-Cache — offline schlägt
  alles sofort fehl statt still zu cachen oder Schreibvorgänge zu stauen.
- Konto löschen: erst Freundschaften/Anfragen (beide Richtungen), dann Code, Profil, Nutzer.

## Konsequenzen
+ Alles über Rules erzwingbar, keine Functions, Abfragen ohne Composite-Indizes.
− Namensauflösung kostet einen Lesezugriff je Eintrag (bei kleinen Listen unkritisch).
− Kein Offline-Cache der Freundesliste (FIREBASE.md skizzierte ihn) — bewusst zurückgestellt.
