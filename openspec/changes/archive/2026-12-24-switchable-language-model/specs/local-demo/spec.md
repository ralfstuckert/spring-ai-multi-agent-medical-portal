# Spec Delta

## MODIFIED Requirements

### Requirement: Start nur bei freien Voraussetzungen
Das Startskript MUST den Start ablehnen, bevor es baut oder einen Dienst startet, wenn der gewählte Anbieter des Sprachmodells unbekannt ist, dessen API-Key fehlt oder einer der Ports 8080, 8081, 8082 oder 8093 bis 8096 belegt ist. Die Meldung MUST die Ursache nennen.

#### Scenario: Port belegt
- **WHEN** ein anderer Prozess auf Port 8081 lauscht und `start` aufgerufen wird
- **THEN** startet das Skript keinen Dienst
- **AND** meldet, dass Port 8081 belegt ist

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
