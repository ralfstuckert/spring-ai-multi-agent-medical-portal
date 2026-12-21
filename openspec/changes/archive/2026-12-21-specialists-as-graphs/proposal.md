# Proposal

## Why

Der Dialog der Fachagenten steckt heute in verschachtelten Bedingungen, die bei jeder Nachricht aus einem gespeicherten Zustand ableiten, wo das Gespräch steht. Als Graph mit Spring AI Agent werden die Schritte und ihre Übergänge sichtbar. Zugleich entsteht so die Grundlage für Phase 4: Dort wird ein unterbrochener Graph-Lauf direkt zu einem A2A-Task, der auf Eingabe wartet.

## What Changes

- Die Fachagenten führen ihren Dialog als Graph mit Spring AI Agent 0.8.1 aus Maven Central. Die Schritte sind: Angaben sammeln, suchen, Option wählen, bestätigen, buchen.
- Jede Rückfrage an den Patienten unterbricht den Graph. Die nächste Nachricht setzt ihn an dieser Stelle fort.
- Der Zwischenstand eines unterbrochenen Laufs wird in Postgres gespeichert. Dazu kommt je Fachagent eine neue Migration mit einer eigenen Tabelle hinzu. Die bestehenden Migrationen bleiben unverändert.
- Die bisherige Tabelle `sessions` wird nicht mehr beschrieben. Sie bleibt vorerst bestehen, damit keine Daten ungefragt gelöscht werden.

Nicht enthalten:

- A2A bleibt auf Protokoll 0.3, die A2A-Module von Spring AI Agent werden noch nicht genutzt.
- Antworttexte, Agent-Cards und das Verhalten im Dialog ändern sich nicht. Das gilt auch für bekannte Eigenheiten, etwa dass nach einer Buchung weitere Optionen aus derselben Liste gebucht werden können.
- Der Orchestrator bleibt unverändert.
- Ein Sprachmodell wird in den Fachagenten weiterhin nicht verwendet.

## Capabilities

### New Capabilities

Keine.

### Modified Capabilities

- `appointment-booking`: Neue Anforderung, dass ein begonnener Dialog einen Neustart des Fachagenten übersteht. Das gilt heute schon, war aber nicht festgehalten und ist das Hauptrisiko dieses Umbaus.

## Impact

- **Code:** nur `specialist-agent-core`, dazu je eine neue Migration in den beiden Fachagenten
- **Abhängigkeiten:** `org.springframework.experimental.ai:spring-ai-agent` und `spring-ai-agent-checkpoint` 0.8.1. Beide sind als experimentell gekennzeichnet und bringen kein A2A-SDK mit.
- **Laufende Unterhaltungen:** Dialoge, die vor dem Update begonnen wurden, starten nach dem Update von vorn.
- **Unverändert:** Ports, Agent-Cards, A2A-Schnittstelle, Antworttexte, Provider-Mocks, Orchestrator
