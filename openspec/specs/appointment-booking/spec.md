# appointment-booking Specification

## Purpose

Patienten finden und buchen im Dialog einen Zahnarzt- oder Augenarzttermin über mehrere Anbieter hinweg.

## Requirements

### Requirement: Fehlende Angaben erfragen
Das System SHALL nach Stadt und Datum fragen, solange eine dieser Angaben für die Terminsuche fehlt.

#### Scenario: Stadt fehlt
- **WHEN** der Patient "Morgen Zahnarzt" schreibt
- **THEN** fragt das System nach der Stadt
- **AND** es startet keine Suche

### Requirement: Termine aller Anbieter anzeigen
Das System SHALL die Termine aller angebundenen Anbieter des Fachgebiets in einer nummerierten, nach Beginn sortierten Liste anzeigen und zu jedem Termin den Anbieter nennen.

#### Scenario: Suche nach Zahnarzttermin
- **WHEN** der Patient "Morgen Zahnarzt in Berlin" schreibt
- **THEN** enthält die Antwort Termine beider Zahnarzt-Anbieter
- **AND** die Unterhaltung hat die Phase `SEARCH_RESULTS_READY`

#### Scenario: Suche nach Augenarzttermin
- **WHEN** der Patient "Morgen Augenarzt in Berlin" schreibt
- **THEN** enthält die Antwort Termine beider Augenarzt-Anbieter
- **AND** die Unterhaltung hat die Phase `SEARCH_RESULTS_READY`

### Requirement: Auswahl vor der Buchung bestätigen lassen
Das System SHALL einen ausgewählten Termin erst nach ausdrücklicher Bestätigung buchen.

#### Scenario: Termin auswählen
- **GIVEN** dem Patienten wurde eine Terminliste angezeigt
- **WHEN** der Patient "1" schreibt
- **THEN** merkt das System den ersten Termin vor und fragt nach einer Bestätigung
- **AND** die Unterhaltung hat die Phase `AWAITING_CONFIRMATION`

#### Scenario: Unbekannte Auswahl
- **GIVEN** dem Patienten wurde eine Terminliste angezeigt
- **WHEN** seine Antwort zu keinem Termin passt
- **THEN** bittet das System um eine Optionsnummer oder Options-ID

#### Scenario: Bestätigung ablehnen
- **GIVEN** ein Termin ist vorgemerkt
- **WHEN** der Patient "nein" schreibt
- **THEN** wird nichts gebucht
- **AND** der Patient kann einen anderen Termin aus der Liste wählen

### Requirement: Termin beim richtigen Anbieter buchen
Das System SHALL einen bestätigten Termin bei dem Anbieter buchen, von dem er stammt, und dem Patienten die Buchungsreferenz nennen.

#### Scenario: Buchung bestätigen
- **GIVEN** ein Termin von Anbieter A ist vorgemerkt
- **WHEN** der Patient "ja" schreibt
- **THEN** bucht das System den Termin bei Anbieter A und nennt die Referenz
- **AND** die Unterhaltung hat den Status `COMPLETED` und die Phase `BOOKED`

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

### Requirement: Nach der Buchung neu beginnen
Nach einer Buchung SHALL das System die nächste Nachricht derselben Unterhaltung als Beginn eines neuen Buchungsdialogs behandeln. Optionen aus der vorherigen Suche MUST NOT mehr buchbar sein.

#### Scenario: Weitere Nachricht nach der Buchung
- **GIVEN** der Patient hat einen Termin gebucht
- **WHEN** er in derselben Unterhaltung "2" schreibt
- **THEN** merkt das System keine Option aus der vorherigen Liste vor
- **AND** fragt nach Stadt und Datum
