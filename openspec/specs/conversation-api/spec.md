# conversation-api Specification

## Purpose

Clients führen über REST eine Unterhaltung mit dem Portal und verfolgen ihren Stand per Server-Sent Events.

## Requirements

### Requirement: Unterhaltung beginnen
Das System SHALL über REST eine neue Unterhaltung anlegen und deren eindeutige ID zurückgeben.

#### Scenario: Neue Unterhaltung
- **WHEN** ein Client `POST /api/conversations` aufruft
- **THEN** enthält die Antwort eine `conversationId` und den Status `ACTIVE`

### Requirement: Nachricht an passenden Fachagenten leiten
Das System SHALL jede Nachricht entweder an genau einen passenden Fachagenten leiten oder eine Rückfrage stellen, wenn keiner eindeutig zuständig ist.

#### Scenario: Eindeutiges Anliegen
- **WHEN** der Patient "Ich brauche morgen einen Zahnarzttermin in Berlin" sendet
- **THEN** nennt die Antwort den Zahnarzt-Agenten als `route`

#### Scenario: Unklares Anliegen
- **WHEN** kein Fachagent eindeutig zuständig ist
- **THEN** antwortet das System mit einer Rückfrage

### Requirement: Stand per SSE verfolgen
Das System SHALL Abonnenten einer Unterhaltung den aktuellen Stand sofort und danach bei jeder Änderung senden.

#### Scenario: Stream öffnen
- **WHEN** ein Client `GET /api/conversations/{id}/events` für eine bestehende Unterhaltung aufruft
- **THEN** erhält er ein `conversation`-Event mit dem aktuellen Stand
