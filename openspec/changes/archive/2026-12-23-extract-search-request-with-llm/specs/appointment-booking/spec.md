# Spec Delta

## MODIFIED Requirements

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

## ADDED Requirements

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
