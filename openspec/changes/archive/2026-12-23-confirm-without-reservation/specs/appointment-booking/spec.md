# Spec Delta

## ADDED Requirements

### Requirement: Bei Zustimmung mit Vorbehalt nachfragen
Enthält eine Zustimmung einen Vorbehalt wie "aber" oder "lieber" oder einen Tag, der dem vorgemerkten Termin widerspricht, MUST das System nicht buchen. Es SHALL sagen, dass noch nichts gebucht ist, den vorgemerkten Termin mit Praxis, Datum und Uhrzeit nennen und erneut fragen. Der Termin SHALL vorgemerkt bleiben. Nennt die Nachricht einen anderen Termin der Liste, SHALL stattdessen dieser vorgemerkt werden.

#### Scenario: Ja, aber an einem anderen Tag
- **GIVEN** ein Termin am 24.12.2026 um 09:10 ist vorgemerkt
- **WHEN** der Patient "ja, aber lieber im Januar" schreibt
- **THEN** bucht das System nichts und nennt in der Rückfrage Praxis, Datum und Uhrzeit
- **AND** die Phase bleibt `AWAITING_CONFIRMATION`

#### Scenario: Anderer Tag ohne Vorbehalt
- **GIVEN** ein Termin am 24.12.2026 ist vorgemerkt
- **WHEN** der Patient "ja, am 27.12." schreibt
- **THEN** bucht das System nichts und fragt nach

#### Scenario: Passender Tag
- **GIVEN** heute ist der 23.12.2026 und ein Termin am 24.12.2026 ist vorgemerkt
- **WHEN** der Patient "ja, den Termin morgen" schreibt
- **THEN** bucht das System den vorgemerkten Termin

#### Scenario: Nach der Rückfrage bestätigen
- **GIVEN** das System hat nach "ja, aber lieber im Januar" nachgefragt
- **WHEN** der Patient "ja" schreibt
- **THEN** bucht das System den vorgemerkten Termin

#### Scenario: Anderer Termin der Liste
- **GIVEN** der Termin um 09:10 ist vorgemerkt und dieselbe Praxis hat um 15:20 frei
- **WHEN** der Patient "ja, aber lieber 15:20" schreibt
- **THEN** merkt das System den Termin um 15:20 vor und bucht nichts
