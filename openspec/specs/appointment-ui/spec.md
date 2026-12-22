# appointment-ui Specification

## Purpose

Der Buchungsdialog lässt sich in MCP-Hosts wie ChatGPT oder MCPJam als Oberfläche darstellen und per Klick bedienen; die Fachagenten beschreiben die Oberfläche mit A2UI.

## Requirements

### Requirement: Oberfläche nur auf Ankündigung
Ein Fachagent SHALL eine A2UI-Oberfläche nur dann mitsenden, wenn die Nachricht des Aufrufers ankündigt, dass er A2UI 1.0 mit dem Basis-Katalog darstellen kann. Ohne diese Ankündigung MUST die Antwort genau der Antwort ohne A2UI entsprechen. Die Agent-Card SHALL die Unterstützung der A2UI-Erweiterung mit dem Basis-Katalog nennen.

#### Scenario: Aufruf ohne Ankündigung
- **WHEN** ein Aufrufer "Morgen Zahnarzt in Berlin" ohne A2UI-Ankündigung sendet
- **THEN** enthält die Antwort Text und Daten wie bisher und keine Oberfläche

#### Scenario: Aufruf mit Ankündigung
- **WHEN** ein Aufrufer dieselbe Nachricht mit A2UI-Ankündigung sendet
- **THEN** enthält die Antwort denselben Text und dieselben Daten
- **AND** zusätzlich eine A2UI-Oberfläche

#### Scenario: Agent-Card
- **WHEN** ein Client die Agent-Card eines Fachagenten abruft
- **THEN** nennt sie die A2UI-Erweiterung in Version 1.0 mit dem Basis-Katalog

### Requirement: Oberfläche je Dialogschritt
Die Oberfläche SHALL dem Stand des Dialogs folgen: Bei Suchergebnissen zeigt sie jede Option mit Praxis, Zeit, Anbieter und Preis und je einer Schaltfläche zur Auswahl. Bei einer vorgemerkten Option zeigt sie diese mit den Schaltflächen "Buchen" und "Nicht buchen". Nach der Buchung zeigt sie die Buchungsreferenz ohne Schaltflächen. In den übrigen Schritten zeigt sie den Antworttext.

#### Scenario: Suchergebnisse
- **GIVEN** der Aufrufer hat A2UI angekündigt
- **WHEN** die Suche vier Optionen liefert
- **THEN** zeigt die Oberfläche vier Optionen mit je einer Auswahl-Schaltfläche

#### Scenario: Vorgemerkte Option
- **GIVEN** der Aufrufer hat A2UI angekündigt und eine Option ausgewählt
- **THEN** zeigt die Oberfläche die Option mit "Buchen" und "Nicht buchen"

#### Scenario: Buchung
- **GIVEN** der Aufrufer hat A2UI angekündigt und die Buchung bestätigt
- **THEN** zeigt die Oberfläche die Buchungsreferenz und keine Schaltflächen

### Requirement: Klick wirkt wie Texteingabe
Ein Fachagent SHALL einen Klick aus der Oberfläche wie die entsprechende Texteingabe behandeln: die Auswahl der n-ten Option wie "n", "Buchen" wie "ja", "Nicht buchen" wie "nein". Ein Klick, der nicht zum Dialogstand passt, MUST wie die entsprechende Texteingabe beantwortet werden.

#### Scenario: Option per Klick wählen
- **GIVEN** die Oberfläche zeigt vier Optionen
- **WHEN** der Aufrufer einen Klick auf die zweite Option sendet
- **THEN** antwortet der Agent wie auf die Eingabe "2"

#### Scenario: Per Klick buchen
- **GIVEN** eine Option ist vorgemerkt
- **WHEN** der Aufrufer einen Klick auf "Buchen" sendet
- **THEN** bucht der Agent die Option und schließt den Task ab

### Requirement: Oberfläche als MCP App ausliefern
Das Portal SHALL am Tool `conversation_step` auf eine UI-Ressource verweisen und diese als MCP App ausliefern, die A2UI-Oberflächen darstellt. Kündigt der MCP-Client bei der Initialisierung MCP Apps an, SHALL das Tool-Ergebnis zusätzlich die A2UI-Oberfläche des Fachagenten enthalten. Ohne diese Ankündigung MUST das Tool-Ergebnis unverändert bleiben.

#### Scenario: UI-Ressource lesen
- **WHEN** ein MCP-Client die am Tool genannte UI-Ressource liest
- **THEN** erhält er eine HTML-Seite vom Typ MCP App, die ohne externe Skripte auskommt

#### Scenario: Client mit MCP Apps
- **GIVEN** der MCP-Client hat MCP Apps angekündigt
- **WHEN** er `conversation_step` mit "Morgen Zahnarzt in Berlin" aufruft
- **THEN** enthält das Ergebnis den Antworttext und die A2UI-Oberfläche mit den Optionen

#### Scenario: Client ohne MCP Apps
- **GIVEN** der MCP-Client hat MCP Apps nicht angekündigt
- **WHEN** er `conversation_step` aufruft
- **THEN** ist das Ergebnis dasselbe wie bisher

### Requirement: Buchung per Klick im MCP-Host
Ein Patient SHALL in einem MCP-Host mit MCP Apps einen Termin nach seiner ersten Nachricht allein per Klick auswählen und buchen können, in einer einzigen Ansicht je Auftrag. Gibt der Host den Modellkontext an das Sprachmodell weiter, SHALL das Modell danach wissen, was gebucht ist.

#### Scenario: Termin in Claude Desktop buchen
- **WHEN** der Patient in Claude Desktop "Morgen Zahnarzt in Berlin" schreibt, eine Option anklickt und "Buchen" anklickt
- **THEN** zeigt dieselbe Ansicht nacheinander die vorgemerkte Option und die Buchungsreferenz

#### Scenario: Neue Bitte nach Buchung per Klick
- **GIVEN** der Patient hat in Claude Desktop einen Zahnarzttermin per Klick gebucht
- **WHEN** er danach "Ich brauche außerdem einen Augenarzttermin" schreibt
- **THEN** zeigt das Modell Augenarzttermine und fragt nicht mehr nach einer Auswahl für den Zahnarzttermin

#### Scenario: Termin in MCPJam buchen
- **WHEN** der Patient in MCPJam "Morgen Zahnarzt in Berlin" schreibt, eine Option anklickt und "Buchen" anklickt
- **THEN** zeigt dieselbe Ansicht die Buchungsreferenz

### Requirement: Klick aktualisiert die Ansicht an Ort und Stelle
Das Portal SHALL ein Tool anbieten, mit dem die MCP App einen Klick sendet. Das Tool SHALL nur für die App, nicht für das Sprachmodell sichtbar sein. Das Portal MUST den Klick ohne erneutes Routing an den zugewiesenen Fachagenten leiten und die neue Oberfläche zurückgeben. Die App SHALL die neue Oberfläche in derselben Ansicht zeigen, ohne eine Modellrunde auszulösen. Scheitert der Klick, MUST die Ansicht das anzeigen und weitere Klicks annehmen.

#### Scenario: Option über die App wählen
- **GIVEN** die Unterhaltung ist dem Zahnarzt-Agenten zugewiesen und zeigt Suchergebnisse
- **WHEN** die App einen Klick auf die erste Option sendet
- **THEN** meldet das Ergebnis die Phase `AWAITING_CONFIRMATION`
- **AND** enthält die Oberfläche mit "Buchen" und "Nicht buchen"

#### Scenario: Klick vor der Zuweisung
- **WHEN** die App einen Klick für eine Unterhaltung ohne zugewiesenen Agenten sendet
- **THEN** antwortet das Portal mit einem Tool-Fehler

#### Scenario: Klick scheitert
- **GIVEN** das Portal antwortet auf einen Klick mit einem Tool-Fehler
- **WHEN** der Patient in der Ansicht "Buchen" anklickt
- **THEN** zeigt die Ansicht, dass der Klick nicht angekommen ist
- **AND** nimmt weitere Klicks an

#### Scenario: Tool für das Modell verborgen
- **WHEN** ein MCP-Client die Tools auflistet
- **THEN** ist das Klick-Tool nur für die App sichtbar

### Requirement: Modell erfährt Klicks über den Modellkontext
Nach jedem beantworteten Klick SHALL die App den Antworttext des Fachagenten als Modellkontext an den Host melden, ohne eine Modellrunde auszulösen. Bietet der Host das nicht an oder lehnt er die Meldung ab, MUST die Ansicht bedienbar bleiben.

#### Scenario: Host ohne Modellkontext
- **WHEN** der Host keinen Modellkontext anbietet und der Patient klickt
- **THEN** zeigt die Ansicht die Antwort des Agenten und nimmt weitere Klicks an

### Requirement: Oberfläche nur in `_meta`
Enthält ein Tool-Ergebnis eine A2UI-Oberfläche, SHALL es die A2UI-Nachrichten in `_meta["org.a2ui/ui"].messages` tragen und MUST sie nicht in den `content` legen, den Hosts dem Sprachmodell geben. Die App SHALL die Oberfläche aus `_meta` lesen.

#### Scenario: Client mit MCP Apps
- **GIVEN** der MCP-Client hat MCP Apps angekündigt
- **WHEN** er `conversation_step` mit "Morgen Zahnarzt in Berlin" aufruft
- **THEN** enthält `_meta` des Ergebnisses die Oberfläche mit den Optionen
- **AND** enthält der `content` nur den Antworttext

#### Scenario: Host gibt die Ressource nicht weiter
- **GIVEN** der Host ersetzt eingebettete Ressourcen vor der App durch Text
- **WHEN** die App das Tool-Ergebnis erhält
- **THEN** zeigt sie die Oberfläche aus `_meta`

### Requirement: Optionen nicht doppelt im Chat
Enthält ein Tool-Ergebnis eine A2UI-Oberfläche, SHALL der Antworttext darin nur die erste Zeile der Antwort des Fachagenten enthalten, ergänzt um den Hinweis, dass die Ansicht die Einzelheiten zeigt und Klicks annimmt. Die vollständige Antwort MUST im Verlauf der Unterhaltung erhalten bleiben. Ohne Oberfläche MUST der Antworttext vollständig bleiben.

#### Scenario: Suchergebnisse mit Ansicht
- **GIVEN** der MCP-Client hat MCP Apps angekündigt
- **WHEN** er `conversation_step` mit "Morgen Zahnarzt in Berlin" aufruft
- **THEN** nennt der Antworttext die Zahl der Optionen, aber keine einzelne Option
- **AND** verweist auf die Ansicht

#### Scenario: Einzelheiten nachlesen
- **GIVEN** der Antworttext eines Schritts wurde für die Ansicht gekürzt
- **WHEN** der Client `get_conversation_state` aufruft
- **THEN** enthält der Verlauf die vollständige Antwort des Fachagenten mit allen Optionen

#### Scenario: Suchergebnisse ohne Ansicht
- **GIVEN** der MCP-Client hat MCP Apps nicht angekündigt
- **WHEN** er `conversation_step` mit "Morgen Zahnarzt in Berlin" aufruft
- **THEN** enthält der Antworttext alle Optionen
