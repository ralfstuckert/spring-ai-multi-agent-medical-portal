# Proposal

## Why

Der Orchestrator liest eine Unterhaltung, wartet auf Sprachmodell und Fachagent und überschreibt danach die ganze Zeile. Bricht der Patient in dieser Zeit ab, setzt das Speichern den Status wieder auf `ACTIVE`. Zwei gleichzeitige Nachrichten können sich ebenso gegenseitig aus dem Verlauf löschen.

## What Changes

- **Abbruch bleibt bestehen:** Eine Anfrage, die beim Abbruch noch lief, macht die Unterhaltung nicht wieder aktiv.
- **Buchung bleibt sichtbar:** Hat der Fachagent während des Abbruchs schon gebucht, zeigt die Unterhaltung die Buchung und den Status `COMPLETED`. Der Termin besteht ja beim Anbieter.
- **Keine Nachricht geht verloren:** Bei gleichzeitigen Nachrichten stehen beide mit ihren Antworten im Verlauf.

Nicht enthalten:
- **Umstieg auf Spring AI Session:** Die Session API würde nur den Verlauf schützen, nicht den Status.
- **Laufende Aufrufe von Modell oder Fachagent stoppen,** wenn der Patient abbricht.
- **Gebuchte Termine stornieren.**
- **Gleichzeitige Nachrichten im Fachagenten ordnen.**

## Capabilities

### New Capabilities

Keine.

### Modified Capabilities

- `conversation-api`: Gleichzeitige Änderungen einer Unterhaltung überschreiben sich nicht mehr.

## Impact

- **`orchestrator-service`:** Speichern der Unterhaltung, Ablauf von Nachricht, Klick und Abbruch, eine neue Flyway-Migration.
- **Daten:** Eine zusätzliche Spalte mit Vorgabewert. Bestehende Unterhaltungen bleiben nutzbar, zu übernehmen ist nichts.
- **Unverändert:** Schnittstellen über REST und MCP, Fachagenten, Anbieter und App. Es kommt keine Abhängigkeit hinzu.
