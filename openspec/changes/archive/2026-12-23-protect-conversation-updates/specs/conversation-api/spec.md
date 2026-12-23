# Spec Delta

## ADDED Requirements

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
