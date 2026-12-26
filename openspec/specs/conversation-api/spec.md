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
Das System SHALL jede Nachricht entweder an genau einen passenden angemeldeten Fachagenten leiten oder selbst antworten: mit einer Rückfrage, wenn das Anliegen unklar ist, und mit dem, wobei es helfen kann, wenn kein angemeldeter Fachagent passt.

#### Scenario: Eindeutiges Anliegen
- **WHEN** der Patient "Ich brauche morgen einen Zahnarzttermin in Berlin" sendet
- **THEN** nennt die Antwort den Zahnarzt-Agenten als `route`

#### Scenario: Unklares Anliegen
- **WHEN** kein Fachagent eindeutig zuständig ist
- **THEN** antwortet das System mit einer Rückfrage

#### Scenario: Kein Fachagent passt
- **WHEN** der Patient einen Termin für ein Fachgebiet möchte, für das kein Fachagent angemeldet ist
- **THEN** sagt das System, dass das gerade nicht geht und wobei es helfen kann
- **AND** leitet die Nachricht nicht weiter

### Requirement: Stand per SSE verfolgen
Das System SHALL Abonnenten einer Unterhaltung den aktuellen Stand sofort und danach bei jeder Änderung senden.

#### Scenario: Stream öffnen
- **WHEN** ein Client `GET /api/conversations/{id}/events` für eine bestehende Unterhaltung aufruft
- **THEN** erhält er ein `conversation`-Event mit dem aktuellen Stand

### Requirement: Abbruch gegen laufende Anfragen schützen
Das System MUST einen Abbruch erhalten, der eintrifft, während eine Nachricht oder ein Klick derselben Unterhaltung noch verarbeitet wird. Die laufende Anfrage SHALL den Status `CANCELLED` melden, sofern der Fachagent dabei nicht gebucht hat.

#### Scenario: Abbruch während der Suche
- **GIVEN** der Fachagent bearbeitet eine Nachricht noch
- **WHEN** der Patient die Unterhaltung abbricht und der Fachagent danach mit Terminen antwortet
- **THEN** bleibt der Status der Unterhaltung `CANCELLED`
- **AND** die Antwort auf die Nachricht meldet `CANCELLED`

#### Scenario: Abbruch während einer Rückfrage
- **GIVEN** das System ermittelt noch, welcher Fachagent zuständig ist
- **WHEN** der Patient abbricht und das System danach eine Rückfrage stellen würde
- **THEN** bleibt der Status der Unterhaltung `CANCELLED`

### Requirement: Buchung trotz Abbruch zeigen
Bucht der Fachagent einen Termin, während die Unterhaltung abgebrochen wird, MUST das System die Buchung in der Unterhaltung festhalten und den Status `COMPLETED` melden.

#### Scenario: Abbruch während der Buchung
- **GIVEN** der Fachagent verarbeitet die Bestätigung eines Termins
- **WHEN** der Patient abbricht und der Fachagent danach die Buchung meldet
- **THEN** ist der Status `COMPLETED` und die Phase `BOOKED`
- **AND** der Verlauf enthält den Abbruch und die Buchung

### Requirement: Gleichzeitige Nachrichten erhalten
Das System MUST Nachrichten und Klicks, die gleichzeitig verarbeitet werden, mit ihren Antworten im Verlauf erhalten. Eine Antwort ohne Buchung MUST NOT eine Buchung ersetzen, die währenddessen gespeichert wurde.

#### Scenario: Zwei Nachrichten zugleich
- **WHEN** zwei Nachrichten derselben Unterhaltung gleichzeitig verarbeitet werden
- **THEN** enthält der Verlauf danach beide Nachrichten und beide Antworten

#### Scenario: Buchung überholt eine andere Nachricht
- **GIVEN** eine Nachricht wird noch verarbeitet
- **WHEN** währenddessen eine andere Nachricht derselben Unterhaltung zur Buchung führt
- **THEN** bleibt der Status nach beiden Antworten `COMPLETED`
- **AND** der Verlauf enthält beide Nachrichten

### Requirement: Fachagenten zur Laufzeit finden
Das System SHALL bei jeder Nachricht die gerade angemeldeten Fachagenten berücksichtigen. Ein neu angemeldeter Agent SHALL ohne Neustart und ohne geänderte Konfiguration des Portals nutzbar sein.

#### Scenario: Augenarzt kommt dazu
- **GIVEN** nur der Zahnarzt-Agent ist angemeldet und der Patient hat auf "Ich brauche morgen einen Augenarzttermin in Berlin" erfahren, dass das gerade nicht geht
- **WHEN** der Augenarzt-Agent startet und der Patient den Wunsch in derselben Unterhaltung wiederholt
- **THEN** nennt die Antwort den Augenarzt-Agenten als `route`

#### Scenario: Augenarzt fällt weg
- **GIVEN** beide Fachagenten sind angemeldet
- **WHEN** der Augenarzt-Agent beendet wird und der Patient nach einem Augenarzttermin fragt
- **THEN** sagt das System, dass das gerade nicht geht, und nennt Zahnarzttermine als Möglichkeit

### Requirement: Antwort ohne Fachagenten
Ist kein Fachagent angemeldet, SHALL das System dem Patienten sagen, dass es gerade nicht helfen kann und er es später noch einmal versuchen soll. Der Stand der Unterhaltung MUST erhalten bleiben, auch ein begonnener Dialog.

#### Scenario: Niemand angemeldet
- **GIVEN** ein Termin ist vorgemerkt und danach ist kein Fachagent mehr angemeldet
- **WHEN** der Patient "ja" schreibt
- **THEN** bittet die Antwort ihn, es später noch einmal zu versuchen
- **AND** nichts ist gebucht
- **AND** ist der Fachagent wieder angemeldet, bucht ein erneutes "ja" den Termin

### Requirement: Ausfall der Registry überbrücken
Ist die Registry nicht erreichbar, SHALL das System mit den zuletzt bekannten Fachagenten weiterarbeiten.

#### Scenario: Registry fällt während der Unterhaltung aus
- **GIVEN** der Patient hat Zahnarzttermine zur Auswahl bekommen
- **WHEN** die Registry ausfällt und der Patient einen Termin auswählt
- **THEN** antwortet der Zahnarzt-Agent wie gewohnt
