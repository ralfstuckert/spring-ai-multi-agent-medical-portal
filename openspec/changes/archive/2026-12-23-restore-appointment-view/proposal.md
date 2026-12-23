# Proposal

## Why

Wechselt der Patient in Claude Desktop den Chat und wieder zurück, vergisst die Terminansicht ihren Stand: Sie zeigt erneut die ersten Suchergebnisse, auch wenn schon gebucht ist. Ein Klick darin setzte im Durchlauf vom 22.12.2026 die abgeschlossene Unterhaltung wieder auf `ACTIVE`. Ein Versuch mit zusätzlichem Logging hat bestätigt: Claude Desktop lädt die App bei jedem Wechsel neu und gibt ihr wieder das erste Ergebnis.

## What Changes

- **Stand wiederherstellen:** Lädt der Host die Ansicht neu, zeigt sie den letzten Stand der Unterhaltung, also Suchergebnisse, Vormerkung oder Buchung. Das Portal merkt sich dafür die letzte Oberfläche je Unterhaltung und gibt sie der App über ein eigenes, nur für die App sichtbares Tool.
- **Klick nach der Buchung:** Das Portal leitet ihn nicht mehr an den Fachagenten, sondern antwortet mit der Buchung. Die Unterhaltung bleibt abgeschlossen.
- **Verhalten von Claude Desktop dokumentieren:** Die Bewertung nennt das Neuladen beim Chatwechsel und die eingeklappte Ansicht.

Nicht enthalten:
- Ersatz für eine Ansicht, die der Host einklappt oder gar nicht lädt. Das kann das Portal nicht beheben.
- Kalendereintrag und neues Aussehen der Ansicht.

## Capabilities

### New Capabilities

Keine.

### Modified Capabilities

- `appointment-ui`: Die Ansicht stellt nach dem Neuladen den letzten Stand her; ein Klick nach der Buchung zeigt die Buchung und ändert nichts.

## Impact

- **`orchestrator-service`:** Neue Spalte für die letzte Oberfläche (Flyway-Migration), neues Tool nur für die App, Prüfung auf abgeschlossene Unterhaltungen beim Klick.
- **`a2ui-mcp-app`:** Holt beim Laden den letzten Stand, bevor sie etwas anzeigt.
- **Unverändert:** Fachagenten, A2A, REST und die Tools für das Modell.
- **Doku:** `README.md` und `docs/a2ui-evaluation.md`.
