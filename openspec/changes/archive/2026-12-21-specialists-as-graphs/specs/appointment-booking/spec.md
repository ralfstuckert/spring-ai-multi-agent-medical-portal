## ADDED Requirements

### Requirement: Dialog übersteht Neustart
Das System SHALL einen begonnenen Buchungsdialog nach einem Neustart des Fachagenten an derselben Stelle fortsetzen.

#### Scenario: Neustart während der Auswahl
- **WHEN** der Patient Suchergebnisse erhalten hat
- **AND** der Fachagent danach neu gestartet wird
- **AND** der Patient eine Optionsnummer schickt
- **THEN** merkt das System diese Option aus der zuvor gezeigten Liste vor
- **AND** fragt, ob es den Termin buchen soll

#### Scenario: Neustart vor der Bestätigung
- **WHEN** das System eine Option vorgemerkt und um Bestätigung gebeten hat
- **AND** der Fachagent danach neu gestartet wird
- **AND** der Patient mit "ja" antwortet
- **THEN** bucht das System die vorgemerkte Option beim zugehörigen Anbieter
