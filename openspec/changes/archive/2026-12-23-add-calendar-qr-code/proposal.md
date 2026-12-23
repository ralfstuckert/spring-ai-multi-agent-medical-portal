# Proposal

## Why

Nach der Buchung zeigt die Ansicht nur ID, Anbieter und Referenz. Wann und wo der Termin ist, steht nicht mehr da, und in den Kalender muss der Patient ihn von Hand eintragen. Ein QR-Code bringt den Termin direkt aufs Handy und zeigt in der Vorführung, was eine Oberfläche gegenüber Text leistet.

## What Changes

- **QR-Code nach der Buchung:** Die Buchungsansicht zeigt einen QR-Code. Scannt der Patient ihn mit dem Handy, bietet es den Termin zum Eintragen in den Kalender an.
- **Buchungsansicht mit Zeit und Ort:** Sie nennt zusätzlich Praxis, Datum, Uhrzeit und Adresse.
- **Testdaten:** Die Praxen der Mock-Anbieter bekommen eine erfundene Adresse und eine Termindauer.

Nicht enthalten:
- **Download als Datei:** Claude Desktop hat ihn im Versuch abgelehnt (siehe design.md).
- **QR-Code für Clients ohne Ansicht:** Text und Daten der Antwort bleiben gleich.
- **Neues Aussehen der Ansicht:** Farben, Icons und Überschriften folgen in einem eigenen Change.

## Capabilities

### New Capabilities

Keine.

### Modified Capabilities

- `appointment-ui`: Die Buchungsansicht nennt Zeit und Ort und enthält einen QR-Code mit dem Termin.

## Impact

- **`shared-kernel`:** Optionale Felder für Adresse und Dauer am Termin, auch im MCP-Schema.
- **`provider-mcp-mock`:** Adresse und Dauer je Praxis in den vier Profilen.
- **`specialist-agent-core`:** Kalendereintrag, QR-Code und erweiterte Buchungskarte. Neue Abhängigkeit `com.google.zxing:core`.
- **Unverändert:** `a2ui-mcp-app`, `orchestrator-service`, REST und die Tools für das Modell.
- **Doku:** `README.md` und `docs/a2ui-evaluation.md`.
