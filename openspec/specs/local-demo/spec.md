# local-demo Specification

## Purpose

Der ganze Stack des Portals lässt sich lokal mit einem Befehl starten, abfragen und wieder stoppen, damit man die Demo ohne Vorarbeit vorführen kann.

## Requirements

### Requirement: Stack mit einem Befehl starten
Das Startskript SHALL mit `start` die ausführbaren JARs bauen und danach Postgres, die Registry, die vier Provider-Mocks, beide Fachagenten und den Orchestrator starten. Es SHALL erst zurückkehren, wenn alle Dienste bereit sind, und dann die Adressen für MCP und REST nennen. Mit `--skip-build` SHALL es die vorhandenen JARs verwenden.

#### Scenario: Start aus sauberem Zustand
- **WHEN** kein Dienst des Stacks läuft und `start` aufgerufen wird
- **THEN** laufen danach alle acht Dienste und Postgres
- **AND** beide Fachagenten stehen im Verzeichnis der Registry
- **AND** das Skript nennt `http://localhost:9080/mcp` als MCP-Endpunkt

#### Scenario: Start ohne Build
- **WHEN** die JARs schon gebaut sind und `start --skip-build` aufgerufen wird
- **THEN** startet der Stack ohne Maven-Lauf

### Requirement: Start nur bei freien Voraussetzungen
Das Startskript MUST den Start ablehnen, bevor es baut oder einen Dienst startet, wenn der gewählte Anbieter des Sprachmodells unbekannt ist, dessen API-Key fehlt oder einer der Ports 9080 bis 9083 oder 9093 bis 9096 belegt ist. Die Meldung MUST die Ursache nennen.

#### Scenario: Port belegt
- **WHEN** ein anderer Prozess auf Port 9081 lauscht und `start` aufgerufen wird
- **THEN** startet das Skript keinen Dienst
- **AND** meldet, dass Port 9081 belegt ist

#### Scenario: API-Key fehlt
- **WHEN** kein Anbieter angegeben ist, `OPENAI_API_KEY` nicht gesetzt ist und `start` aufgerufen wird
- **THEN** startet das Skript keinen Dienst und nennt die fehlende Variable

#### Scenario: API-Key für Claude fehlt
- **GIVEN** `OPENAI_API_KEY` ist gesetzt, `ANTHROPIC_API_KEY` nicht
- **WHEN** Claude gewählt ist und `start` aufgerufen wird
- **THEN** startet das Skript keinen Dienst und nennt `ANTHROPIC_API_KEY`

#### Scenario: Unbekannter Anbieter
- **WHEN** als Anbieter ein unbekannter Wert angegeben ist und `start` aufgerufen wird
- **THEN** startet das Skript keinen Dienst und nennt die erlaubten Werte

#### Scenario: Dienst wird nicht bereit
- **WHEN** ein Dienst innerhalb der Wartezeit nicht bereit wird
- **THEN** beendet das Skript die schon gestarteten Dienste
- **AND** nennt den Dienst und die letzten Zeilen seines Logs

### Requirement: Nur eigene Prozesse stoppen
Das Startskript SHALL mit `stop` genau die Dienst-Prozesse beenden, die es mit `start` begonnen hat, und keine anderen. Postgres SHALL es nur stoppen, wenn `start` den Container gestartet hat. Die Daten in Postgres SHALL erhalten bleiben.

#### Scenario: Stoppen nach dem Start
- **WHEN** der Stack mit `start` läuft und `stop` aufgerufen wird
- **THEN** lauscht danach keiner der acht Dienste mehr auf seinem Port

#### Scenario: Postgres lief schon vorher
- **WHEN** Postgres vor `start` schon lief und danach `stop` aufgerufen wird
- **THEN** läuft Postgres weiter

#### Scenario: Stoppen ohne laufenden Stack
- **WHEN** `stop` aufgerufen wird und der Stack nicht läuft
- **THEN** beendet das Skript keinen Prozess und meldet das

### Requirement: Zustand abfragen
Das Startskript SHALL mit `status` für jeden Dienst anzeigen, ob er läuft und bereit ist, und wo sein Log liegt.

#### Scenario: Ein Dienst ist ausgefallen
- **WHEN** der Stack läuft, der Dentist-Agent aber beendet wurde, und `status` aufgerufen wird
- **THEN** zeigt das Skript den Dentist-Agenten als nicht laufend und alle anderen als bereit

### Requirement: Einzelnen Dienst steuern
Das Startskript SHALL mit `start <dienst>` und `stop <dienst>` einen einzelnen Dienst starten oder stoppen, ohne die anderen zu berühren. `start <dienst>` SHALL erst zurückkehren, wenn der Dienst bereit ist, bei einem Fachagenten also auch angemeldet.

#### Scenario: Fachagent kommt dazu
- **GIVEN** der Stack läuft und der Augenarzt-Agent wurde mit `stop ophthalmologist-agent` gestoppt
- **WHEN** `start ophthalmologist-agent` aufgerufen wird
- **THEN** steht der Augenarzt-Agent danach im Verzeichnis der Registry
- **AND** alle anderen Dienste laufen ohne Neustart weiter

#### Scenario: Unbekannter Dienst
- **WHEN** `start` oder `stop` mit einem unbekannten Namen aufgerufen wird
- **THEN** ändert das Skript nichts und nennt die möglichen Namen

#### Scenario: Dienst läuft schon
- **WHEN** `start` für einen Dienst aufgerufen wird, der schon läuft
- **THEN** startet das Skript ihn nicht noch einmal und meldet das
