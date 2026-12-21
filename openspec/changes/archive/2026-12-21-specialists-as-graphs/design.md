# Design

## Context

Motivation: siehe proposal.md.

`SpecialistAgentService` lädt heute bei jeder Nachricht einen gespeicherten Zustand und entscheidet anhand der Phase und der vorhandenen Daten, welcher Schritt dran ist. Spring AI Agent 0.8.1 bietet Graphen mit Knoten, bedingten Kanten und Schleifen. Ein Knoten kann den Lauf unterbrechen (`InteractionRequiredException`). Mit `resumeResult` läuft er mit einem neuen Wert weiter. Damit das auch nach einem Neustart klappt, braucht es einen `CheckpointStore`. Mitgeliefert werden nur Speicher im Arbeitsspeicher und in Dateien.

Geprüft:

- Das Kernmodul und `spring-ai-agent-checkpoint` 0.8.1 hängen nicht vom A2A-SDK ab, sodass kein Konflikt mit dem SDK 0.3 des Projekts entsteht.
- Spring AI Agent nutzt Jackson 3 (`tools.jackson`), das Projekt Jackson 2. Beide liegen in getrennten Paketen.

## Goals / Non-Goals

**Goals:**

- Die Schritte des Dialogs stehen ausdrücklich als Graph im Code
- Ein Lauf pro Unterhaltung, unterbrochen bei jeder Rückfrage, fortgesetzt mit der nächsten Nachricht
- Nach außen exakt dasselbe Verhalten wie vorher, nachgewiesen wie in Phase 2

**Non-Goals:**

- A2A 1.0 und die A2A-Server-Module von Spring AI Agent, das kommt in Phase 4
- Glätten bekannter Eigenheiten wie der Stadterkennung oder des erneuten Buchens nach einer Buchung

## Decisions

### Graph ohne Sprachmodell
Gebaut wird mit `graphAgent { }`, nicht mit `modelGraphAgent`, weil die Fachagenten heute regelbasiert arbeiten. Ein Sprachmodell wäre eine Verhaltensänderung.

### Ein Lauf je Unterhaltung
Die Unterhaltungs-ID ist Session-ID und Lauf-ID zugleich. Gibt es zu einer Unterhaltung einen gespeicherten Zwischenstand, setzt `resumeResult` den Lauf mit der Nachricht fort. Sonst startet ein neuer Lauf. Das entspricht dem späteren A2A-Modell, in dem ein Task ein Lauf ist.

### Knoten und Kanten
Durch den Graph läuft ein Zustandsobjekt mit der Sitzung (Stadt, Datum, Ergebnisse, Auswahl, Buchung), der letzten Nachricht und der Antwort darauf:

- `erfassen` übernimmt Stadt und Datum aus jeder Nachricht und verzweigt dann. Die Bedingungen werden in dieser Reihenfolge geprüft: bestätigte Auswahl → `buchen`, offene Bestätigung → `bestaetigen`, vorhandene Ergebnisse → `auswaehlen`, fehlende Angaben → `nachfragen`, sonst → `suchen`.
- Jeder dieser Knoten erzeugt die Antwort und führt zu `warten`. Dieser Knoten unterbricht den Lauf mit der Antwort und gibt beim Fortsetzen die neue Nachricht an `erfassen` zurück.

Bei der Umsetzung zeigte sich: Der eingebaute Unterbrechungsknoten von Spring AI Agent gibt nach dem Fortsetzen nur die neue Nachricht weiter, der Zustand ginge verloren. Deshalb gibt es genau einen eigenen Knoten `warten` statt einer Unterbrechung je Schritt. Die Verzweigung in `erfassen` entspricht damit eins zu eins der bisherigen Fallunterscheidung.

Der Weg nach der Buchung zurück zur Auswahl bildet das heutige Verhalten nach. Der Lauf endet deshalb nie von selbst. Ob er nach der Buchung enden soll, wird in Phase 4 entschieden, weil es dort den Status des A2A-Tasks bestimmt.

Die Unterbrechung trägt die fertige Antwort an den Orchestrator. Der Wert beim Fortsetzen ist die nächste Nachricht. Jede Unterbrechung übernimmt zuerst Stadt und Datum aus der neuen Nachricht, wie es heute bei jeder Nachricht geschieht.

### Limit für Knotenausführungen
Spring AI Agent bricht einen Lauf nach 100 Knotenausführungen ab, und dieser Zähler wird mit dem Zwischenstand gespeichert. Weil ein Lauf eine ganze Unterhaltung umfasst, wäre schon nach etwa 25 Nachrichten Schluss. Das Limit steht deshalb auf 10.000. Bei etwa vier Knoten pro Nachricht reicht das für rund 2.500 Nachrichten, und eine echte Endlosschleife bricht trotzdem ab. Endet der Lauf in Phase 4 nach der Buchung, entschärft sich die Grenze.

### Zwischenstände in Postgres
Ein eigener `CheckpointStore` speichert den `ResumeState` als JSON in `<schema>.agent_checkpoints`, mit der Lauf-ID als Schlüssel. Die Tabelle entsteht über eine neue Migration V2 je Fachagent. V1 bleibt unverändert, damit die Flyway-Prüfsummen gültig bleiben.

Alternative: `FileCheckpointStore`. Damit läge der Zustand außerhalb der Datenbank, und der Agent wäre an ein Dateisystem gebunden.

### Alte Tabelle `sessions` behalten
Sie wird nicht mehr gelesen oder beschrieben. Das Löschen folgt in einer späteren Phase mit einer eigenen Migration, damit Datenverlust nicht nebenbei passiert.

## Risks / Trade-offs

- [Der Zustand lässt sich mit Jackson 3 nicht sauber speichern und wieder einlesen] → Das prüft ein Spike am Anfang mit Postgres und Neustart. Scheitert er, halte ich an und melde mich, bevor weiterer Code entsteht.
- [Spring AI Agent ist experimentell, die API kann sich ändern] → Die Version ist fest auf 0.8.1 gesetzt, und alles liegt in einem Modul.
- [Kleine Verhaltensabweichungen durch die neue Struktur] → Derselbe Vergleich aller Antworten wie in Phase 2, erweitert um einen Neustart mitten im Dialog.
- [Laufende Unterhaltungen gehen beim Update verloren] → Für eine Demo vertretbar. Proposal und README weisen darauf hin.

## Migration Plan

Mit dem Update läuft die neue Migration V2. Begonnene Unterhaltungen starten neu. Zum Zurückrollen genügt es, den Commit zurückzunehmen. Die zusätzliche Tabelle stört den alten Stand nicht.
