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

### Requirement: Klick wirkt wie Texteingabe
Ein Fachagent SHALL einen Klick aus der Oberfläche wie die entsprechende Texteingabe behandeln: die Auswahl einer Zeit wie die Options-ID des Termins, "Termin buchen" wie "ja", "Andere Praxis" wie "nein". Ein Klick, der nicht zum Dialogstand passt, MUST wie die entsprechende Texteingabe beantwortet werden.

#### Scenario: Option per Klick wählen
- **GIVEN** die Oberfläche zeigt mehrere Zeiten
- **WHEN** der Aufrufer einen Klick auf die Zeit des Termins `X-12` sendet
- **THEN** antwortet der Agent wie auf die Eingabe "X-12"

#### Scenario: Zeit per Klick wechseln
- **GIVEN** ein Termin ist vorgemerkt und die Oberfläche zeigt andere Zeiten der Praxis
- **WHEN** der Aufrufer einen Klick auf eine dieser Zeiten sendet
- **THEN** ist dieser Termin vorgemerkt und es wurde nichts gebucht

#### Scenario: Zurück zur Übersicht
- **GIVEN** ein Termin ist vorgemerkt
- **WHEN** der Aufrufer einen Klick auf "Andere Praxis" sendet
- **THEN** zeigt die Oberfläche wieder die Karten aller Praxen

#### Scenario: Per Klick buchen
- **GIVEN** eine Option ist vorgemerkt
- **WHEN** der Aufrufer einen Klick auf "Termin buchen" sendet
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
- **WHEN** der Patient in Claude Desktop "Morgen Zahnarzt in Berlin" schreibt, eine Zeit anklickt, zu einer anderen Zeit der Praxis wechselt und "Termin buchen" anklickt
- **THEN** zeigt dieselbe Ansicht nacheinander die beiden vorgemerkten Termine und die Buchungsreferenz des zweiten

#### Scenario: Neue Bitte nach Buchung per Klick
- **GIVEN** der Patient hat in Claude Desktop einen Zahnarzttermin per Klick gebucht
- **WHEN** er danach "Ich brauche außerdem einen Augenarzttermin" schreibt
- **THEN** zeigt das Modell Augenarzttermine und fragt nicht mehr nach einer Auswahl für den Zahnarzttermin

#### Scenario: Termin in MCPJam buchen
- **WHEN** der Patient in MCPJam "Morgen Zahnarzt in Berlin" schreibt, eine Zeit anklickt und "Termin buchen" anklickt
- **THEN** zeigt dieselbe Ansicht die Buchungsreferenz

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
Enthält ein Tool-Ergebnis eine A2UI-Oberfläche, SHALL der Antworttext darin nur die erste Zeile der Antwort des Fachagenten enthalten, ergänzt um den Hinweis auf die Ansicht. Hat der MCP-Client MCP Apps angekündigt, SHALL auch der Verlauf in Tool-Ergebnissen mehrzeilige Antworten so kürzen. Gespeichert und über REST MUST die vollständige Antwort erhalten bleiben, ebenso in Tool-Ergebnissen für Clients ohne MCP Apps.

#### Scenario: Suchergebnisse mit Ansicht
- **GIVEN** der MCP-Client hat MCP Apps angekündigt
- **WHEN** er `conversation_step` mit "Morgen Zahnarzt in Berlin" aufruft
- **THEN** nennt der Antworttext die Zahl der Optionen, aber keine einzelne Option
- **AND** verweist auf die Ansicht

#### Scenario: Einzelheiten nachlesen
- **GIVEN** der Antworttext eines Schritts wurde für die Ansicht gekürzt
- **WHEN** ein Client die Unterhaltung über REST oder als MCP-Client ohne MCP Apps abruft
- **THEN** enthält der Verlauf die vollständige Antwort des Fachagenten mit allen Optionen

#### Scenario: Verlauf mit Ansicht
- **GIVEN** der MCP-Client hat MCP Apps angekündigt und Suchergebnisse erhalten
- **WHEN** er `get_conversation_state` aufruft
- **THEN** enthält der Verlauf keine einzelne Option, sondern den Verweis auf die Ansicht
- **AND** einzeilige Antworten wie Vormerkung und Buchung mit Referenz bleiben unverändert

#### Scenario: Suchergebnisse ohne Ansicht
- **GIVEN** der MCP-Client hat MCP Apps nicht angekündigt
- **WHEN** er `conversation_step` mit "Morgen Zahnarzt in Berlin" aufruft
- **THEN** enthält der Antworttext alle Optionen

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

### Requirement: Fachgebiet am Icon erkennen
Die Oberfläche eines Fachagenten SHALL in jedem Dialogschritt neben der Überschrift das Icon seines Fachgebiets zeigen: einen Zahn beim Zahnarzt, ein Auge beim Augenarzt. Das Icon SHALL einen Alternativtext mit dem Fachgebiet haben. Es MUST ohne Nachladen aus dem Netz sichtbar sein. Ist für einen Agenten kein Icon hinterlegt, SHALL die Oberfläche ohne Icon erscheinen.

#### Scenario: Wechsel vom Zahnarzt zum Augenarzt
- **GIVEN** der Patient hat in der Ansicht einen Zahnarzttermin gebucht und sieht dort den Zahn
- **WHEN** er danach einen Augenarzttermin sucht
- **THEN** zeigt die neue Ansicht das Auge
- **AND** die Ansicht der Zahnarztbuchung zeigt weiter den Zahn

#### Scenario: Agent ohne Icon
- **GIVEN** für einen Fachagenten ist kein Icon hinterlegt
- **WHEN** er eine Oberfläche sendet
- **THEN** enthält sie die Überschrift ohne Icon

### Requirement: Kurze Überschrift beim Vormerken
Merkt das System einen Termin vor, SHALL die Oberfläche als Überschrift eine kurze Frage zeigen, ohne Options-ID und ohne den vollständigen Antworttext. Antwortet das System in dieser Phase mit einer Rückfrage oder einem Hinweis, SHALL die Überschrift diesen Text zeigen. Der Antworttext für Modell und Clients ohne Oberfläche MUST unverändert bleiben.

#### Scenario: Termin vorgemerkt
- **GIVEN** der Aufrufer hat A2UI angekündigt
- **WHEN** er einen Termin auswählt
- **THEN** lautet die Überschrift "Passt dieser Termin?"
- **AND** der Antworttext nennt weiterhin Options-ID, Praxis und Zeit

#### Scenario: Gewünschte Zeit nicht frei
- **GIVEN** ein Termin ist vorgemerkt
- **WHEN** der Patient eine Zeit nennt, die nicht frei ist
- **THEN** sagt die Überschrift, dass zu dieser Zeit kein Termin frei ist

### Requirement: Darstellung folgt dem Host
Nennt der Host eine helle oder dunkle Darstellung, SHALL die Ansicht sie beim Laden und bei jeder Änderung übernehmen. Nennt er keine, SHALL die Einstellung des Betriebssystems gelten. Texte und Schaltflächen MUST in beiden Darstellungen lesbar sein.

#### Scenario: Host in dunkler Darstellung
- **GIVEN** der Host nennt die dunkle Darstellung, das Betriebssystem steht auf hell
- **WHEN** die Ansicht lädt
- **THEN** erscheint sie dunkel

#### Scenario: Host ohne Angabe
- **GIVEN** der Host nennt keine Darstellung
- **WHEN** die Ansicht lädt
- **THEN** folgt sie dem Betriebssystem

### Requirement: Texte der Anbieter nur als Text anzeigen
Die Ansicht SHALL Texte aus einer Oberfläche als Text anzeigen. HTML in Namen oder Beschreibungen MUST NOT ausgeführt oder als Markup dargestellt werden.

#### Scenario: HTML im Praxisnamen
- **WHEN** eine Oberfläche einen Praxisnamen mit HTML-Markup enthält
- **THEN** zeigt die Ansicht das Markup wörtlich an

### Requirement: Fachgebiet an der Farbe erkennen
Ein Fachagent SHALL den Farbton seines Fachgebiets mit jeder Oberfläche mitsenden, sofern einer hinterlegt ist. Die Ansicht SHALL Schaltflächen und Icons in diesem Farbton zeigen, in heller und dunkler Darstellung. Schrift auf Schaltflächen und Icons MUST bei jedem Farbton einen Kontrast von mindestens 4,5:1 haben. Fehlt der Farbton oder ist er ungültig, SHALL die Ansicht ihre Standardfarbe verwenden.

#### Scenario: Zwei Fachgebiete in einem Chat
- **WHEN** der Patient erst einen Zahnarzt- und dann einen Augenarzttermin sucht
- **THEN** erscheint die Ansicht des Zahnarztes in Blaugrün und die des Augenarztes in Violett

#### Scenario: Farbe über alle Schritte
- **GIVEN** der Patient sieht die Suchergebnisse des Augenarztes in Violett
- **WHEN** er einen Termin vormerkt und bucht
- **THEN** bleibt die Ansicht in jedem Schritt violett, auch nach einem Chatwechsel

#### Scenario: Agent ohne Farbton
- **GIVEN** für einen Fachagenten ist kein Farbton hinterlegt
- **WHEN** er eine Oberfläche sendet
- **THEN** zeigt die Ansicht ihre Standardfarbe

#### Scenario: Ungültiger Farbton
- **WHEN** eine Oberfläche als Farbton einen Text oder eine Zahl außerhalb von 0 bis 359 enthält
- **THEN** zeigt die Ansicht ihre Standardfarbe
