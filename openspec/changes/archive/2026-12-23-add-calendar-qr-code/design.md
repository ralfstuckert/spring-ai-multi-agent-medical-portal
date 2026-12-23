# Design

## Context

Motivation: siehe proposal.md, Why. Ein Versuch mit einem erfundenen Termin am 23.12.2026 in Claude Desktop 19.56994.0:

| Weg | Ergebnis |
|---|---|
| Download über den Host (`ui/download-file`, `.ics`) | abgelehnt mit `isError: true`, ohne Grund; keine Datei angekommen |
| Download per Link in der App | keine Datei angekommen |
| QR-Code mit ganzem Kalender (`VCALENDAR`) | Handy öffnet den Termin in Outlook |
| QR-Code nur mit dem Termin (`VEVENT`) | Handy öffnet den Termin in Outlook |

Weitere Rahmenbedingungen:
- Die App stellt nur A2UI dar und kennt weder Fachgebiet noch Dialog.
- Die Komponente `Image` des Basis-Katalogs nimmt `data:`-Adressen an und zeigt ein Bild ohne Variante in seiner eigenen Größe, höchstens so breit wie die Ansicht.
- Der Termin liegt nach der Buchung als gewählte Option in der Sitzung des Agenten, mit Titel und Beginn als Text ohne Zeitzone. Dauer und Adresse fehlen bisher.

## Goals / Non-Goals

**Goals:**
- Der Code funktioniert ohne Server, Tunnel und Internet, also auch in der lokalen Vorführung.
- Die App bleibt unverändert.

**Non-Goals:**
- Zeitzonen je Praxis. Die Mocks liefern Ortszeit, das Portal vermittelt nur in Deutschland.
- Erinnerungen, Absagen oder spätere Änderungen des Kalendereintrags.

## Decisions

**Der Fachagent erzeugt den QR-Code als A2UI-Bild.** Er kennt den Termin und beschreibt schon heute die Oberfläche. Der Code reist als `data:`-Adresse in der Komponente `Image` und damit nur in `_meta`, das Modell sieht ihn nicht. Weil das Portal die letzte Oberfläche speichert, bleibt er auch nach einem Chatwechsel stehen. Verworfen:
- **In der App erzeugen:** Sie müsste Termine verstehen und bräuchte eine weitere Bibliothek im Bündel.
- **Bild vom Portal laden:** Die App darf ohne Freigabe keine fremden Adressen laden, und der Host müsste das Portal erreichen.
- **QR-Code mit Link auf eine Datei:** Das Handy erreicht `localhost` nicht.

**Inhalt ist ein einzelnes `VEVENT`.** Beide Varianten haben funktioniert, diese ergibt den kleineren Code. Er enthält Titel, Beginn, Ende, Ort und die Referenz als Beschreibung. Beginn und Ende stehen als Ortszeit ohne Zeitzone, so wie die Anbieter sie nennen. Verworfen ist UTC: Im Durchlauf in Claude Desktop trug das Handy einen Termin um 11:00 als „10:00 (GMT)“ in Outlook ein, statt ihn umzurechnen. Eine Angabe wie `TZID=Europe/Berlin` verlangt nach RFC 5545 eine Zeitzonendefinition und macht den Code größer. Komma, Semikolon, Rückstrich und Zeilenumbruch werden zu Leerzeichen. RFC 5545 verlangt sie maskiert, das Handy zeigte im Durchlauf aber „Musterallee 27\, Berlin“ mit Rückstrich an. Ohne diese Zeichen ist der Eintrag gültig und überall lesbar; in der Ansicht bleiben sie stehen. Lange Zeilen bleiben ungefaltet, weil Scanner das Falten nicht sicher auflösen.

**SVG statt PNG.** Der Agent schreibt die Module als Pfad in ein SVG mit weißem Grund und vier Modulen Rand. Das bleibt scharf, braucht keine Bildverarbeitung auf dem Server und ist auch bei dunkler Darstellung lesbar. ZXing `core` berechnet das Muster mit Fehlerkorrektur M, wie im Versuch. Eine eigene Berechnung wäre viel Code für ein gelöstes Problem.

**Adresse und Dauer stehen am Termin.** `RecommendationOption` bekommt `address` und `durationMinutes`, beide optional. Die Mocks setzen sie je Praxis, die Stadt der Suche kommt wie beim Namen dazu. Fehlt die Dauer oder ist der Beginn nicht lesbar, zeigt die Ansicht die Buchung ohne QR-Code, statt ein Ende zu raten. Ältere gespeicherte Dialoge verhalten sich ebenso. Die Adresse in `BookingConfirmation` zu legen schied aus: Der Mock kennt beim Buchen nur die ID, nicht die Stadt der Suche.

**Buchungskarte nennt den Termin.** Unter „Termin gebucht“ stehen Praxis, Datum mit Uhrzeit, Adresse, die Zusammenfassung des Anbieters, die Referenz und der QR-Code mit dem Hinweis, ihn mit der Handykamera zu scannen. Der Alternativtext nennt den Termin, damit die Angaben auch ohne Bild zugänglich sind.

## Risks / Trade-offs

- [Claude Desktop zeigt `data:`-Bilder in der App nicht an; der Versuch nutzte ein direkt eingebettetes SVG] → Prüfung in Claude Desktop vor dem Abschluss. Bleibt das Bild leer, wird dieses Design ergänzt.
- [Ein Handy in einer anderen Zeitzone trägt die Uhrzeit in seiner Zone ein] → Das Portal vermittelt nur in Deutschland. Die Ansicht nennt die Uhrzeit zusätzlich als Text.
- [Andere Handys verstehen den Code nicht] → Geprüft ist nur das Handy des Nutzers mit Outlook. Zeit und Ort stehen zusätzlich als Text da.
- [Lange Namen machen den Code dichter] → Ein Test liest den Code für die längste Praxis der Mocks zurück.
- [Wer den Bildschirm sieht, kann den Termin scannen] → Dieselben Angaben stehen als Text in der Ansicht.
- [Die Oberfläche wird um einige Kilobyte größer] → Sie geht nicht ans Modell. Die Größe wird gemessen und in der Bewertung genannt.
