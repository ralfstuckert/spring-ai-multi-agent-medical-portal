# Proposal

## Why

Die beiden Fachagenten und die vier Provider-Mocks sind fast identische Kopien. In den nächsten Phasen werden die Fachagenten grundlegend umgebaut, und ohne Zusammenlegung wäre jede Änderung doppelt nötig.

## What Changes

- Ein neues Modul `specialist-agent-core` enthält die gemeinsame Logik der Fachagenten.
- `dentist-agent-service` und `ophthalmologist-agent-service` bleiben eigenständige Dienste. Sie enthalten nur noch Startklasse, Konfiguration und Datenbankmigration.
- Ein Modul `provider-mcp-mock` ersetzt die vier Provider-Mocks. Es wird viermal mit unterschiedlichem Profil gestartet.
- Veraltete MCP-Aufrufe werden durch die aktuellen ersetzt.
- README und Smoke-Test werden angepasst.

Für Entwickler ändert sich:

- **BREAKING:** Die Mocks starten mit einem Profil statt über ein eigenes Modul.
- **BREAKING:** Die Agenten-Einstellungen `app.dentist.*` und `app.ophthalmologist.*` heißen einheitlich `app.specialist.*`. Umgebungsvariablen wie `DENTIST_DB_URL` bleiben gleich.

Nicht enthalten:

- Dialoglogik und Antworttexte ändern sich nicht.
- A2A bleibt auf Protokoll 0.3.
- Der Orchestrator wird nicht umgebaut, nur seine veralteten MCP-Aufrufe werden ersetzt.

## Capabilities

### New Capabilities

Keine.

### Modified Capabilities

Keine. Das Verhalten bleibt gleich, die bestehenden Specs `appointment-booking`, `conversation-api` und `mcp-access` gelten unverändert.

## Impact

- **Module:** vier entfallen, zwei kommen dazu; statt neun sind es sieben
- **Laufzeit:** weiterhin sieben Dienste auf denselben Ports
- **Unverändert:** Agentennamen, Agent-Cards, MCP-Tools, Testdaten und Datenbankschemas
- **Skripte und Doku:** `scripts/smoke-test.sh`, `README.md`
