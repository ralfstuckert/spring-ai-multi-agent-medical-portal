# Spec Delta

## ADDED Requirements

### Requirement: Gebuchten Termin per QR-Code übernehmen
Nach der Buchung SHALL die Oberfläche einen QR-Code zeigen, der den Termin als Kalendereintrag mit Titel, Beginn, Ende, Ort und Buchungsreferenz selbst enthält. Er MUST ohne Zugriff auf einen Server nutzbar sein. Ein Alternativtext SHALL den Termin nennen. Sind Beginn oder Dauer nicht bekannt, MUST die Oberfläche die Buchung ohne QR-Code zeigen.

#### Scenario: QR-Code nach der Buchung
- **GIVEN** der Aufrufer hat A2UI angekündigt und einen Termin am 24.12.2026 um 10:20 mit 30 Minuten Dauer vorgemerkt
- **WHEN** er die Buchung bestätigt
- **THEN** enthält die Oberfläche einen QR-Code, dessen Kalendereintrag um 10:20 Ortszeit beginnt und um 10:50 endet
- **AND** der Eintrag nennt Praxis, Adresse und Buchungsreferenz

#### Scenario: Termin in der Sommerzeit
- **GIVEN** ein Termin am 01.07.2027 um 10:20 ist vorgemerkt
- **WHEN** der Aufrufer die Buchung bestätigt
- **THEN** beginnt der Kalendereintrag um 10:20 Ortszeit

#### Scenario: Mit dem Handy scannen
- **GIVEN** der Patient hat in Claude Desktop einen Termin gebucht
- **WHEN** er den QR-Code mit dem Handy scannt
- **THEN** bietet das Handy an, den Termin mit derselben Uhrzeit wie in der Ansicht und mit der Adresse einzutragen

#### Scenario: Dauer unbekannt
- **GIVEN** der Anbieter nennt für den Termin keine Dauer
- **WHEN** der Aufrufer die Buchung bestätigt
- **THEN** zeigt die Oberfläche die Buchungsreferenz ohne QR-Code

#### Scenario: Aufrufer ohne Oberfläche
- **GIVEN** der Aufrufer hat A2UI nicht angekündigt
- **WHEN** er die Buchung bestätigt
- **THEN** enthält die Antwort keinen QR-Code

## MODIFIED Requirements

### Requirement: Oberfläche je Dialogschritt
Die Oberfläche SHALL dem Stand des Dialogs folgen: Bei Suchergebnissen zeigt sie je Praxis eine Karte mit Name, Anbieter, Beschreibung und Preis und je Termin eine Schaltfläche mit der Uhrzeit. Bei einem vorgemerkten Termin zeigt sie Praxis, Datum und Uhrzeit, die anderen Zeiten der Praxis als Schaltflächen und die Schaltflächen "Termin buchen" und "Andere Praxis". Nach der Buchung zeigt sie Termin und Buchungsreferenz ohne Schaltflächen. In den übrigen Schritten zeigt sie den Antworttext.

#### Scenario: Suchergebnisse
- **GIVEN** der Aufrufer hat A2UI angekündigt
- **WHEN** die Suche zwei Praxen mit je drei Terminen liefert
- **THEN** zeigt die Oberfläche zwei Karten mit je drei Zeit-Schaltflächen in zeitlicher Reihenfolge

#### Scenario: Vorgemerkte Option
- **GIVEN** der Aufrufer hat A2UI angekündigt und einen von drei Terminen einer Praxis ausgewählt
- **WHEN** der Agent antwortet
- **THEN** zeigt die Oberfläche den Termin mit "Termin buchen" und "Andere Praxis"
- **AND** die beiden anderen Zeiten der Praxis als Schaltflächen, aber keine Zeiten anderer Praxen

#### Scenario: Praxis mit nur einem Termin
- **GIVEN** der vorgemerkte Termin ist der einzige seiner Praxis
- **WHEN** der Agent die Bestätigung zeigt
- **THEN** enthält die Oberfläche keinen Abschnitt für andere Zeiten

#### Scenario: Buchung
- **GIVEN** der Aufrufer hat A2UI angekündigt
- **WHEN** er die Buchung bestätigt
- **THEN** zeigt die Oberfläche Praxis, Datum, Uhrzeit, Adresse und die Buchungsreferenz
- **AND** keine Schaltflächen
