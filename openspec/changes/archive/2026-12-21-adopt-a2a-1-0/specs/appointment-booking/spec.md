## ADDED Requirements

### Requirement: Nach der Buchung neu beginnen
Nach einer Buchung SHALL das System die nächste Nachricht derselben Unterhaltung als Beginn eines neuen Buchungsdialogs behandeln. Optionen aus der vorherigen Suche MUST NOT mehr buchbar sein.

#### Scenario: Weitere Nachricht nach der Buchung
- **GIVEN** der Patient hat einen Termin gebucht
- **WHEN** er in derselben Unterhaltung "2" schreibt
- **THEN** merkt das System keine Option aus der vorherigen Liste vor
- **AND** fragt nach Stadt und Datum
