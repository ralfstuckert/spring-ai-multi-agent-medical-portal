# Spec Delta

## MODIFIED Requirements

### Requirement: Stack mit einem Befehl starten
Das Startskript SHALL mit `start` die ausführbaren JARs bauen und danach Postgres, die vier Provider-Mocks, beide Fachagenten und den Orchestrator starten. Es SHALL erst zurückkehren, wenn alle Dienste bereit sind, und dann die Adressen für MCP und REST nennen. Mit `--skip-build` SHALL es die vorhandenen JARs verwenden.

#### Scenario: Start aus sauberem Zustand
- **WHEN** kein Dienst des Stacks läuft und `start` aufgerufen wird
- **THEN** laufen danach alle sieben Dienste und Postgres
- **AND** das Skript nennt `http://localhost:9080/mcp` als MCP-Endpunkt

#### Scenario: Start ohne Build
- **WHEN** die JARs schon gebaut sind und `start --skip-build` aufgerufen wird
- **THEN** startet der Stack ohne Maven-Lauf

### Requirement: Start nur bei freien Voraussetzungen
Das Startskript MUST den Start ablehnen, bevor es einen Dienst startet, wenn `OPENAI_API_KEY` fehlt oder einer der Ports 9080, 9081, 9082 oder 9093 bis 9096 belegt ist. Die Meldung MUST die Ursache nennen.

#### Scenario: Port belegt
- **WHEN** ein anderer Prozess auf Port 9081 lauscht und `start` aufgerufen wird
- **THEN** startet das Skript keinen Dienst
- **AND** meldet, dass Port 9081 belegt ist

#### Scenario: API-Key fehlt
- **WHEN** `OPENAI_API_KEY` nicht gesetzt ist und `start` aufgerufen wird
- **THEN** startet das Skript keinen Dienst und nennt die fehlende Variable

#### Scenario: Dienst wird nicht bereit
- **WHEN** ein Dienst innerhalb der Wartezeit nicht bereit wird
- **THEN** beendet das Skript die schon gestarteten Dienste
- **AND** nennt den Dienst und die letzten Zeilen seines Logs
