# Proposal

## Why

Fachagenten und Orchestrator sprechen heute A2A 0.3 über einen selbst gebauten Adapter in `shared-kernel`. Jeder Aufruf gilt dort als eigener Task, und Rückfragen sind nicht als solche erkennbar. Spring AI Agent bringt einen A2A-Server für Protokoll 1.0 mit, der den Graph-Lauf aus Phase 3 direkt als A2A-Task anbietet: Wartet der Graph auf den Patienten, steht der Task auf „input-required“. So wird der Dialog auch im Protokoll sichtbar.

## What Changes

- **BREAKING:** Die Fachagenten sprechen A2A 1.0 (Transport HTTP+JSON) über den A2A-Server von Spring AI Agent 0.8.1. Grundlage ist das A2A-SDK 1.4 (`org.a2aproject.sdk`). Clients für A2A 0.3 funktionieren nicht mehr.
- Der Graph-Lauf einer Unterhaltung ist ein A2A-Task. Die Unterhaltungs-ID ist die Kontext-ID. Jede Rückfrage setzt den Task auf „input-required“, mit dem Text der Antwort und ihren strukturierten Daten (Phase, Fakten, Optionen, Buchung) als Daten-Part.
- **BREAKING:** Nach einer Buchung endet der Lauf, der Task ist abgeschlossen und enthält die Buchung als Artefakt. Eine weitere Nachricht beginnt einen neuen Dialog. Aus der alten Liste lässt sich nicht mehr nachbuchen.
- A2A-Tasks werden in Postgres gespeichert, damit ein wartender Task einen Neustart übersteht.
- Der Orchestrator spricht die Fachagenten mit dem Client des A2A-SDK an. Er merkt sich die ID eines wartenden Tasks in seiner Unterhaltung und setzt ihn mit der nächsten Nachricht fort.
- Das `a2a-playground` wird auf A2A 1.0 umgestellt.
- Entfernt werden das alte A2A-SDK 0.3, der Adapter `A2aSdkSupport` in `shared-kernel` und die seit Phase 3 ungenutzte Tabelle `sessions` (eigene Migration, die alten Sitzungsdaten gehen dabei verloren).

Nicht enthalten:

- Der A2A-Client von Spring AI Agent (`A2ANativeRemoteAgent`), Begründung im Design
- Abbrechen eines wartenden Tasks aus dem Orchestrator heraus
- Änderungen am Routing, an REST, SSE oder MCP des Orchestrators
- A2UI, das ist Phase 5

## Capabilities

### New Capabilities

- `specialist-a2a`: die A2A-1.0-Schnittstelle der Fachagenten, also Agent-Card, Tasks, Rückfragen, Abschluss nach der Buchung und Fortsetzen nach einem Neustart

### Modified Capabilities

- `appointment-booking`: Nach einer Buchung beginnt eine weitere Nachricht einen neuen Dialog

## Impact

- **Module:** `specialist-agent-core`, `orchestrator-service`, `shared-kernel`, `a2a-playground`, dazu je eine neue Migration in beiden Fachagenten
- **Abhängigkeiten:** neu `spring-ai-agent-a2a-server-httpjson` und `spring-ai-agent-a2a-server-autoconfigure` 0.8.1 sowie der SDK-Client 1.4; entfernt `io.github.a2asdk` 0.3.3
- **Schnittstellen:** A2A-Pfade ohne `/v1`-Präfix, zum Beispiel `POST /message:send`. Die Agent-Card bleibt unter `/.well-known/agent-card.json`.
- **Daten:** Die Tabelle `sessions` wird gelöscht. Laufende Unterhaltungen starten neu.
- **Unverändert:** Ports, Agentennamen, Antworttexte während des Dialogs, REST, SSE und MCP des Orchestrators, Provider-Mocks
