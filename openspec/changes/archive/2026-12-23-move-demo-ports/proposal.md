# Proposal

## Why

Das Portal und eine zweite Demo-Anwendung, das Cruise Portal, benutzen dieselben Ports. Deshalb lassen sie sich nicht gleichzeitig in Claude Desktop vorführen.

## What Changes

- Der Orchestrator lauscht auf 9080 statt 8080, die Fachagenten auf 9081 und 9082 statt 8081 und 8082, die Anbieter auf 9093 bis 9096 statt 8093 bis 8096.
- Skripte und Anleitungen nennen die neuen Ports.
- **BREAKING:** Hosts wie Claude Desktop müssen `http://localhost:9080/mcp` eintragen.

Nicht enthalten:
- **Änderungen am Cruise Portal.** Es behält seine Ports.
- **Postgres:** Beide Anwendungen benutzen dafür schon verschiedene Ports.

## Capabilities

### New Capabilities

Keine.

### Modified Capabilities

- `local-demo`: Das Startskript prüft und nennt die neuen Ports.

## Impact

- **Konfiguration** aller Dienste, `scripts/`, `docs/`.
- **Unverändert:** Verhalten, Schnittstellen und Daten.
