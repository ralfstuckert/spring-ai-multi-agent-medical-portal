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
Ein Patient SHALL in einem MCP-Host mit MCP Apps einen Termin nach seiner ersten Nachricht allein per Klick auswählen und buchen können. Das Sprachmodell des Hosts SHALL danach wissen, was gebucht ist.

#### Scenario: Termin in MCPJam buchen
- **WHEN** der Patient in MCPJam "Morgen Zahnarzt in Berlin" schreibt, eine Option anklickt und "Buchen" anklickt
- **THEN** zeigt die Oberfläche die Buchungsreferenz

#### Scenario: Neue Bitte nach Buchung per Klick
- **GIVEN** der Patient hat in MCPJam einen Zahnarzttermin per Klick gebucht
- **WHEN** er danach "Ich brauche außerdem einen Augenarzttermin" schreibt
- **THEN** zeigt das Modell Augenarzttermine und fragt nicht mehr nach einer Auswahl für den Zahnarzttermin

### Requirement: Klick als Nachricht über das Modell des Hosts
Ein Klick auf eine Schaltfläche der MCP App SHALL beim Host eine Nachricht im Namen des Patienten auslösen, deren Text der Fachagent an der Schaltfläche festlegt. Das Sprachmodell des Hosts führt den Dialog damit über `conversation_step` fort. Nach einem Klick MUST die Ansicht ihre Schaltflächen sperren.

#### Scenario: Option wählen
- **GIVEN** die App zeigt Suchergebnisse
- **WHEN** der Patient bei der zweiten Option auf „Wählen“ klickt
- **THEN** schickt die App dem Host die Nachricht „Ich wähle Option 2.“
- **AND** nimmt diese Ansicht keine weiteren Klicks an

#### Scenario: Schaltfläche trägt ihren Text
- **GIVEN** der Aufrufer hat A2UI angekündigt
- **WHEN** die Suche Optionen liefert
- **THEN** trägt jede Auswahl-Schaltfläche im Kontext ihrer Aktion den Text, den ein Klick schickt

### Requirement: Klick ohne Nachrichten des Hosts
Bietet der Host keine Nachrichten der App an oder lehnt er eine ab, SHALL die App den Text der Schaltfläche als Hinweis zum Abtippen zeigen und die Schaltflächen wieder freigeben.

#### Scenario: Host lehnt die Nachricht ab
- **WHEN** der Host die Nachricht mit einem Fehler beantwortet
- **THEN** zeigt die App den Text der Schaltfläche als Hinweis und nimmt wieder Klicks an

### Requirement: A2UI nur für den Nutzer bestimmt
Enthält ein Tool-Ergebnis des Portals eine A2UI-Oberfläche, SHALL die Ressource mit der Zielgruppe `user` gekennzeichnet sein, damit Hosts das rohe JSON aus dem Kontext des Sprachmodells lassen können.

#### Scenario: Ergebnis mit Oberfläche
- **GIVEN** der MCP-Client hat MCP Apps angekündigt
- **WHEN** er `conversation_step` mit "Morgen Zahnarzt in Berlin" aufruft
- **THEN** trägt die A2UI-Ressource im Ergebnis die Zielgruppe `user` und keine andere
