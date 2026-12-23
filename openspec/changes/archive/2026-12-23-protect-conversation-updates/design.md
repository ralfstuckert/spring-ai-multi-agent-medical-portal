# Design

## Context

Motivation: siehe proposal.md, Why.

- `ConversationOrchestratorService` liest den Stand am Anfang von `respond` und `click` und speichert am Ende. Dazwischen liegen Aufrufe von Modell und Fachagent, die viele Sekunden dauern können.
- `cancelConversation` liest und speichert ebenfalls ohne Prüfung.
- `JdbcConversationRepository.save` überschreibt alle Spalten. Fehlt die Zeile, legt es sie an.
- `ConversationSnapshot` geht unverändert an REST, SSE und MCP.
- Der Fund stammt aus dem Code. Ein Test, der ihn nachstellt, steht deshalb am Anfang der Umsetzung.

## Goals / Non-Goals

**Goals:**
- Kein Schreibvorgang überschreibt unbemerkt einen neueren Stand.
- Modell und Fachagent werden bei einem Konflikt nicht noch einmal aufgerufen.

**Non-Goals:**
- Anfragen einer Unterhaltung der Reihe nach abarbeiten.
- Den Abbruch einer schon gebuchten Unterhaltung ändern. Er setzt wie bisher `CANCELLED`, die Buchung bleibt im Verlauf.

## Decisions

**Versionsspalte statt Sperre.** `orchestrator.conversations` bekommt `version BIGINT NOT NULL DEFAULT 0`. Ein Update gilt nur für die gelesene Version und erhöht sie um eins. Trifft es keine Zeile, hat jemand anderes geschrieben. Verworfen:
- *Zeile während der Anfrage sperren:* hielte eine Datenbankverbindung über den ganzen Modellaufruf, und der Abbruch müsste warten.
- *Zweite Nachricht mit einem Fehler ablehnen:* Der Fachagent hat sie da schon verarbeitet, der Verlauf würde nicht mehr zu seinem Stand passen.
- *Spring AI Session:* prüft nur Versionen des Verlaufs, siehe proposal.md.

**Version bleibt im Repository.** Das Lesen liefert Stand und Version getrennt, `ConversationSnapshot` bleibt unverändert. So erscheint die Version in keiner Schnittstelle. Anlegen und Ändern werden zwei Methoden, damit eine fehlende Zeile nicht mehr wie ein Konflikt aussieht.

**Bei einem Konflikt das Ergebnis auf den neuen Stand anwenden.** Der Orchestrator liest neu und entscheidet in dieser Reihenfolge:

| Neuer Stand | Eigenes Ergebnis | Gespeichert wird |
|---|---|---|
| beliebig | Buchung | Ergebnis mit Oberfläche, Nachrichten angehängt, `COMPLETED` |
| `CANCELLED` | keine Buchung | nichts, die Anfrage meldet den Abbruch |
| `COMPLETED` | keine Buchung | nur die Nachrichten |
| `ACTIVE` | Rückfrage des Orchestrators | nur die Nachrichten |
| `ACTIVE` | Antwort des Fachagenten | Ergebnis mit Oberfläche, Nachrichten angehängt |

Werden nur Nachrichten angehängt, bleiben Status, Route, Phase, Fakten, wartender Task und Oberfläche des neuen Stands. Die Anfrage gibt dann auch dessen Oberfläche zurück. Ohne Konflikt ändert sich nichts, eine Nachricht nach einer Buchung beginnt also weiter einen neuen Vorgang.

**Abbruch wiederholt sich.** Trifft er auf einen Konflikt, liest er neu und setzt `CANCELLED` auf den neuen Stand.

**Begrenzte Versuche.** Nach fünf Konflikten in Folge endet die Anfrage mit einem Fehler. Jeder Konflikt bedeutet, dass ein anderer Schreibvorgang gelungen ist; so viele sind in einer Unterhaltung nicht zu erwarten.

**Veröffentlicht wird nur Gespeichertes.** SSE-Abonnenten erhalten den zusammengeführten Stand nach dem Speichern.

## Risks / Trade-offs

- [Bei gleichzeitigen Nachrichten steht der zuletzt fertige Dialog im Verlauf unten, auch wenn er früher begann] → Jede Nachricht steht direkt vor ihrer Antwort und trägt ihren Zeitstempel.
- [Zwei gleichzeitige Nachrichten können im Fachagenten denselben Task fortsetzen] → Unverändert; das betrifft den Fachagenten und ist nicht Teil dieses Changes.
- [Bei schnellen Änderungen können SSE-Ereignisse in anderer Reihenfolge ankommen, als gespeichert wurde] → Unverändert; der gespeicherte Stand stimmt.
- [Nach einem Abbruch wartet der Task beim Fachagenten weiter] → Unverändert; die abgebrochene Unterhaltung setzt ihn nicht fort.

## Migration Plan

V4 ergänzt die Spalte beim Start. Bestehende Zeilen bekommen die Version 0. Ältere Programmstände laufen mit der Spalte weiter, schützen aber nicht vor dem Überschreiben.
