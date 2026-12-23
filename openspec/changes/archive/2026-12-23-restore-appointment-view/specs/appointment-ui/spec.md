# Spec Delta

## ADDED Requirements

### Requirement: Ansicht nach dem Neuladen wiederherstellen
Lädt der Host die Ansicht erneut, SHALL die App den letzten Stand der Unterhaltung zeigen statt der Oberfläche aus dem ursprünglichen Tool-Ergebnis. Bis der Stand feststeht, MUST sie keine Klicks annehmen. Kann sie ihn nicht abrufen oder liegt keiner vor, SHALL sie die Oberfläche aus dem ursprünglichen Tool-Ergebnis zeigen.

#### Scenario: Neu geladen nach der Buchung
- **GIVEN** der Patient hat in der Ansicht einen Termin gebucht
- **WHEN** der Host die Ansicht erneut lädt
- **THEN** zeigt sie die Buchungsreferenz ohne Schaltflächen

#### Scenario: Neu geladen mit vorgemerktem Termin
- **GIVEN** der Patient hat in der Ansicht einen Termin vorgemerkt
- **WHEN** der Host die Ansicht erneut lädt und der Patient "Termin buchen" anklickt
- **THEN** ist der vorgemerkte Termin gebucht

#### Scenario: Erstes Laden
- **WHEN** der Host die Ansicht nach der Suche zum ersten Mal lädt
- **THEN** zeigt sie die Suchergebnisse

#### Scenario: Stand nicht abrufbar
- **GIVEN** das Portal antwortet nicht
- **WHEN** der Host die Ansicht erneut lädt
- **THEN** zeigt sie die Oberfläche aus dem ursprünglichen Tool-Ergebnis

### Requirement: Letzte Oberfläche für die App abrufen
Das Portal SHALL ein nur für die App sichtbares Tool anbieten, das den Stand einer Unterhaltung mit der letzten Oberfläche des Fachagenten in `_meta["org.a2ui/ui"].messages` liefert. Der Abruf MUST die Unterhaltung nicht verändern und keinen Fachagenten aufrufen. Über REST und in den Tools für das Modell MUST diese gespeicherte Oberfläche nicht erscheinen.

#### Scenario: Letzten Stand abrufen
- **GIVEN** ein Termin ist per Klick vorgemerkt
- **WHEN** die App den Stand abruft
- **THEN** enthält das Ergebnis die Phase `AWAITING_CONFIRMATION` und die Oberfläche mit "Termin buchen"
- **AND** Verlauf und Status der Unterhaltung sind unverändert

#### Scenario: Keine Oberfläche vorhanden
- **GIVEN** die Unterhaltung wurde nur über REST geführt
- **WHEN** die App den Stand abruft
- **THEN** enthält das Ergebnis den Stand ohne Oberfläche

#### Scenario: Unbekannte Unterhaltung
- **WHEN** die App den Stand einer unbekannten Unterhaltung abruft
- **THEN** antwortet das Portal mit einem Tool-Fehler

### Requirement: Klick nach der Buchung ändert nichts
Ist die Unterhaltung abgeschlossen, SHALL das Portal einen Klick mit dem letzten Stand und dessen Oberfläche beantworten. Es MUST ihn nicht an den Fachagenten leiten und weder Status noch Verlauf ändern.

#### Scenario: Klick in einer veralteten Ansicht
- **GIVEN** der Termin ist gebucht und eine Ansicht zeigt noch die Suchergebnisse
- **WHEN** der Patient darin eine Zeit anklickt
- **THEN** zeigt die Ansicht die Buchungsreferenz
- **AND** die Unterhaltung bleibt im Status `COMPLETED`

## MODIFIED Requirements

### Requirement: Klick aktualisiert die Ansicht an Ort und Stelle
Das Portal SHALL ein Tool anbieten, mit dem die MCP App einen Klick sendet. Das Tool SHALL nur für die App, nicht für das Sprachmodell sichtbar sein. Solange die Unterhaltung nicht abgeschlossen ist, MUST das Portal den Klick ohne erneutes Routing an den zugewiesenen Fachagenten leiten und die neue Oberfläche zurückgeben. Die App SHALL die neue Oberfläche in derselben Ansicht zeigen, ohne eine Modellrunde auszulösen. Scheitert der Klick, MUST die Ansicht das anzeigen und weitere Klicks annehmen.

#### Scenario: Option über die App wählen
- **GIVEN** die Unterhaltung ist dem Zahnarzt-Agenten zugewiesen und zeigt Suchergebnisse
- **WHEN** die App einen Klick auf die erste Zeit sendet
- **THEN** meldet das Ergebnis die Phase `AWAITING_CONFIRMATION`
- **AND** enthält die Oberfläche mit "Termin buchen" und "Andere Praxis"

#### Scenario: Klick vor der Zuweisung
- **WHEN** die App einen Klick für eine Unterhaltung ohne zugewiesenen Agenten sendet
- **THEN** antwortet das Portal mit einem Tool-Fehler

#### Scenario: Klick scheitert
- **GIVEN** das Portal antwortet auf einen Klick mit einem Tool-Fehler
- **WHEN** der Patient in der Ansicht "Termin buchen" anklickt
- **THEN** zeigt die Ansicht, dass der Klick nicht angekommen ist
- **AND** nimmt weitere Klicks an

#### Scenario: Tool für das Modell verborgen
- **WHEN** ein MCP-Client die Tools auflistet
- **THEN** ist das Klick-Tool nur für die App sichtbar
