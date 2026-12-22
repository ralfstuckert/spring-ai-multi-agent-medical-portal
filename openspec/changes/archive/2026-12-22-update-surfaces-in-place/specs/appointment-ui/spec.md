## ADDED Requirements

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

## MODIFIED Requirements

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

## REMOVED Requirements

### Requirement: Klick als Nachricht über das Modell des Hosts
**Reason**: Jeder Klick kostete eine Modellrunde und hängte eine neue Ansicht an den Chat. Der Modellkontext erreicht das Ziel in Hosts, die ihn weitergeben, ohne beides.
**Migration**: Klicks gehen über das Tool nur für die App; das Modell erfährt den Stand über den Modellkontext.

### Requirement: Klick ohne Nachrichten des Hosts
**Reason**: Die App schickt keine Nachrichten mehr; der Rückfall zum Abtippen entfällt mit ihnen.
**Migration**: Ohne Modellkontext beim Host bleibt die Ansicht bedienbar; der Patient kann jederzeit auch tippen.

### Requirement: A2UI nur für den Nutzer bestimmt
**Reason**: Die Zielgruppe `user` hielt das rohe JSON in keinem geprüften Host vom Modell fern: Claude Desktop und MCPJam gaben die Ressource dem Modell, Claude Desktop sogar nur dem Modell und der App einen Platzhalter.
**Migration**: Die Oberfläche liegt nur noch in `_meta`, das beide Hosts der App und nicht dem Modell geben.
