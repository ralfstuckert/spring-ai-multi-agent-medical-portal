# appointment-booking Specification

## Purpose

Patienten finden und buchen im Dialog einen Zahnarzt- oder Augenarzttermin über mehrere Anbieter hinweg.

## Requirements

### Requirement: Fehlende Angaben erfragen
Das System SHALL nach Stadt und Datum fragen, solange eine dieser Angaben für die Terminsuche fehlt. Als Antwort SHALL die bloße Angabe genügen. Angaben, die der Patient nicht gemacht hat, MUST das System erfragen und nicht annehmen.

#### Scenario: Stadt fehlt
- **WHEN** der Patient "Morgen Zahnarzt" schreibt
- **THEN** fragt das System nach der Stadt
- **AND** es startet keine Suche

#### Scenario: Kurze Antwort auf die Rückfrage
- **GIVEN** der Patient hat "Morgen Zahnarzt" geschrieben und das System hat nach der Stadt gefragt
- **WHEN** er "Berlin" schreibt
- **THEN** sucht das System Termine für morgen in Berlin

#### Scenario: Kein bestimmter Tag
- **WHEN** der Patient "Nächste Woche Zahnarzt in Berlin" schreibt
- **THEN** fragt das System nach dem Datum
- **AND** es startet keine Suche

### Requirement: Termine aller Anbieter anzeigen
Das System SHALL die Termine aller angebundenen Anbieter des Fachgebiets nach Praxis gruppiert und durchgehend nummeriert anzeigen und zu jeder Praxis den Anbieter nennen. Die Praxis mit dem frühesten Termin SHALL zuerst stehen, innerhalb einer Praxis SHALL die Liste nach Beginn sortiert sein.

#### Scenario: Suche nach Zahnarzttermin
- **WHEN** der Patient "Morgen Zahnarzt in Berlin" schreibt
- **THEN** enthält die Antwort Termine beider Zahnarzt-Anbieter
- **AND** die Unterhaltung hat die Phase `SEARCH_RESULTS_READY`

#### Scenario: Suche nach Augenarzttermin
- **WHEN** der Patient "Morgen Augenarzt in Berlin" schreibt
- **THEN** enthält die Antwort Termine beider Augenarzt-Anbieter
- **AND** die Unterhaltung hat die Phase `SEARCH_RESULTS_READY`

#### Scenario: Mehrere Zeiten je Praxis
- **GIVEN** Praxis X hat Termine um 09:10 und 15:20, Praxis Y hat einen Termin um 10:20
- **WHEN** die Suche diese Termine liefert
- **THEN** stehen beide Termine von Praxis X als 1 und 2 unter dieser Praxis
- **AND** der Termin von Praxis Y folgt als 3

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
- **THEN** bittet das System um eine Optionsnummer, Uhrzeit oder Options-ID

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

### Requirement: Termin eindeutig bestimmen
Das System SHALL einen Termin über seine Options-ID, seine Uhrzeit oder seine Nummer in der Liste erkennen, in dieser Reihenfolge. Eine Options-ID MUST vollständig übereinstimmen. Ziffern einer Options-ID oder einer Uhrzeit MUST NOT als Nummer gelten.

#### Scenario: Auswahl per Uhrzeit
- **GIVEN** die Liste enthält mindestens zehn Termine und genau einen um 10:20
- **WHEN** der Patient "10:20" schreibt
- **THEN** merkt das System den Termin um 10:20 vor, nicht den zehnten der Liste

#### Scenario: Volle Stunde
- **GIVEN** die Liste enthält genau einen Termin um 11:00
- **WHEN** der Patient "um 11 Uhr" schreibt
- **THEN** merkt das System den Termin um 11:00 vor

#### Scenario: Uhrzeit nicht frei
- **GIVEN** die Liste enthält mindestens zehn Termine, aber keinen um 10:00
- **WHEN** der Patient "10 Uhr" schreibt
- **THEN** merkt das System keinen Termin vor und bittet um eine andere Auswahl

#### Scenario: Auswahl per Options-ID
- **GIVEN** die Liste enthält Termine mit den IDs `X-1` und `X-12`
- **WHEN** der Patient "X-12" schreibt
- **THEN** merkt das System den Termin `X-12` vor

### Requirement: Bei mehrdeutiger Uhrzeit nachfragen
Passt eine Uhrzeit zu Terminen mehrerer Praxen, SHALL das System nachfragen und die passenden Praxen mit ihren Nummern nennen. Es MUST NOT selbst einen dieser Termine auswählen. Ist schon ein Termin vorgemerkt, SHALL ein passender Termin derselben Praxis Vorrang haben.

#### Scenario: Zwei Praxen zur selben Zeit
- **GIVEN** zwei Praxen haben einen Termin um 14:00 und keiner ist vorgemerkt
- **WHEN** der Patient "14:00" schreibt
- **THEN** nennt das System beide Praxen mit der Nummer ihres Termins
- **AND** es ist kein Termin vorgemerkt

#### Scenario: Gleiche Praxis hat Vorrang
- **GIVEN** ein Termin von Praxis X ist vorgemerkt, Praxis X und Praxis Y haben beide um 14:00 frei
- **WHEN** der Patient "lieber 14:00" schreibt
- **THEN** merkt das System den Termin von Praxis X um 14:00 vor

### Requirement: Vorgemerkten Termin wechseln
Solange die Bestätigung offen ist, SHALL das System die Wahl eines anderen Termins aus der Liste annehmen, diesen statt des bisherigen vormerken und erneut nach einer Bestätigung fragen. Bleibt die neue Wahl unklar, MUST das System nachfragen und SHALL den bisherigen Termin vorgemerkt lassen.

#### Scenario: Andere Zeit wählen
- **GIVEN** der Termin um 09:10 ist vorgemerkt
- **WHEN** der Patient einen anderen Termin der Liste nennt
- **THEN** ist dieser Termin vorgemerkt und die Phase bleibt `AWAITING_CONFIRMATION`
- **AND** es wurde nichts gebucht

#### Scenario: Zustimmung mit anderer Zeit
- **GIVEN** der Termin um 09:10 ist vorgemerkt
- **WHEN** der Patient "ja, aber lieber 15:20" schreibt und dieselbe Praxis um 15:20 frei hat
- **THEN** merkt das System den Termin um 15:20 vor und fragt nach einer Bestätigung
- **AND** es wurde nichts gebucht

#### Scenario: Andere Zeit ist nicht frei
- **GIVEN** der Termin um 09:10 ist vorgemerkt
- **WHEN** der Patient "ja, aber um 16:45" schreibt und kein Termin um 16:45 frei ist
- **THEN** meldet das System, dass die Zeit nicht frei ist, und bucht nichts
- **AND** der Termin um 09:10 bleibt vorgemerkt

### Requirement: Zustimmung und Ablehnung eindeutig erkennen
Das System SHALL Zustimmung und Ablehnung nur an ganzen Wörtern erkennen. Enthält eine Nachricht beides, MUST sie als Ablehnung gelten.

#### Scenario: Silbe ist keine Zustimmung
- **GIVEN** ein Termin ist vorgemerkt
- **WHEN** der Patient "lieber im Januar" schreibt
- **THEN** bucht das System nichts und fragt erneut nach einer Bestätigung

#### Scenario: Zustimmung und Ablehnung zugleich
- **GIVEN** ein Termin ist vorgemerkt
- **WHEN** der Patient "ja, ach nein, doch nicht" schreibt
- **THEN** bucht das System nichts und zeigt wieder die Liste

#### Scenario: Zustimmung zum vorgemerkten Termin
- **GIVEN** der Termin um 09:10 ist vorgemerkt
- **WHEN** der Patient "ja, den um 09:10" schreibt
- **THEN** bucht das System diesen Termin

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

### Requirement: Stadt und Datum aus freiem Text erkennen
Das System SHALL Stadt und Datum aus frei formulierten Nachrichten erkennen. Die Stadt MUST ohne Präposition und ohne weitere Teile des Satzes übernommen werden. Relative Tage und Wochentage SHALL das System vom heutigen Datum aus umrechnen, ein Wochentag meint den nächsten Tag dieses Namens. Nennt der Patient vor der Suche eine andere Stadt oder ein anderes Datum, SHALL die neue Angabe gelten.

#### Scenario: Ganzer Satz
- **GIVEN** heute ist der 23.12.2026
- **WHEN** der Patient "Ich brauche morgen einen Zahnarzttermin in Berlin" schreibt
- **THEN** sucht das System Termine am 24.12.2026 in "Berlin"

#### Scenario: Übermorgen
- **GIVEN** heute ist der 23.12.2026
- **WHEN** der Patient "Übermorgen Zahnarzt in Berlin" schreibt
- **THEN** sucht das System Termine am 25.12.2026

#### Scenario: Wochentag nach der Stadt
- **GIVEN** heute ist Mittwoch, der 23.12.2026
- **WHEN** der Patient "Zahnarzt in München am Freitag" schreibt
- **THEN** sucht das System Termine am 25.12.2026 in "München"

#### Scenario: Stadt ohne Präposition
- **WHEN** der Patient "Zahnarzt Berlin, morgen" schreibt
- **THEN** sucht das System Termine für morgen in "Berlin"

#### Scenario: Gruß ist kein Datum
- **WHEN** der Patient "Guten Morgen, ich suche einen Zahnarzt in Berlin" schreibt
- **THEN** fragt das System nach dem Datum

#### Scenario: Stadt vor der Suche korrigieren
- **GIVEN** der Patient hat "Zahnarzt in Berlin" geschrieben und das System hat nach dem Datum gefragt
- **WHEN** er "morgen, aber doch lieber in Hamburg" schreibt
- **THEN** sucht das System Termine für morgen in "Hamburg"

### Requirement: Kein Termin in der Vergangenheit
Liegt das genannte Datum vor dem heutigen Tag, MUST das System nicht suchen. Es SHALL sagen, dass das Datum vergangen ist, und nach einem neuen fragen. Eine schon genannte Stadt SHALL erhalten bleiben.

#### Scenario: Vergangenes Datum
- **GIVEN** heute ist der 23.12.2026
- **WHEN** der Patient "Zahnarzt in Berlin am 01.12.2026" schreibt
- **THEN** startet das System keine Suche und fragt nach einem neuen Datum
- **AND** auf die Antwort "morgen" sucht es Termine am 24.12.2026 in "Berlin"

### Requirement: Dialog übersteht Ausfall der Texterkennung
Kann das System Stadt und Datum nicht auswerten, weil das Sprachmodell nicht antwortet oder keine lesbare Antwort gibt, SHALL es den Patienten bitten, seine Nachricht noch einmal zu schicken. Es MUST NOT suchen, und bereits bekannte Angaben SHALL es behalten.

#### Scenario: Modell nicht erreichbar
- **GIVEN** der Patient hat die Stadt genannt und das Datum fehlt
- **WHEN** er "morgen" schreibt und das Sprachmodell nicht antwortet
- **THEN** bittet das System, die Nachricht noch einmal zu schicken
- **AND** die Phase bleibt `COLLECTING_REQUIREMENTS`

#### Scenario: Erneut senden
- **GIVEN** das System hat nach einem Ausfall um Wiederholung gebeten
- **WHEN** der Patient "morgen" noch einmal schreibt und das Sprachmodell antwortet
- **THEN** sucht das System mit der zuvor genannten Stadt

### Requirement: Buchungsentscheidung ohne Sprachmodell
Sobald eine Terminliste vorliegt, SHALL das System Auswahl, Wechsel, Zustimmung und Ablehnung ohne Sprachmodell auswerten.

#### Scenario: Buchen bei nicht erreichbarem Modell
- **GIVEN** dem Patienten wurde eine Terminliste angezeigt und das Sprachmodell ist für den Fachagenten nicht erreichbar
- **WHEN** er einen Termin anklickt und danach "Termin buchen" anklickt
- **THEN** ist der Termin gebucht
