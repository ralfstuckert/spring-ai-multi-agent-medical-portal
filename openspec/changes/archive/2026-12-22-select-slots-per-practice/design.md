# Design

## Context

Motivation und Umfang stehen in proposal.md, das Verhalten in den Delta-Specs. Für den Entwurf zählt der heutige Stand:

- `RecommendationOption` ist Praxis und Zeit in einem. Der Titel nennt die Praxis, `providerId` und `providerName` nennen den Verbund. Ein Verbund hat mehrere Praxen, gruppieren lässt sich danach also nicht.
- `SpecialistAgentService` hält die sortierte Liste in `lastResults`. Die Nummer einer Option ist ihre Position darin.
- `resolveSelection` sucht zuerst die erste alleinstehende Zahl und erst danach per `contains` die ID. In `DPB-1` findet es deshalb die Zahl 1, und `DPA-1` steckt in `DPA-12`.
- Ist ein Termin vorgemerkt, führen die Kanten des Graphen nur zu `buchen` oder `bestaetigen`. Eine andere Auswahl wird dort nicht erkannt.
- `A2uiAgentExecutor` übersetzt einen Klick in Text, bevor der Graph ihn sieht. Der Graph kennt keine Klicks.
- `Row` aus dem Basis-Katalog bricht nicht um.

## Goals / Non-Goals

**Goals:**
- Klick und Text laufen weiter durch dieselbe Erkennung.
- Keine Nachricht bucht einen anderen Termin als den, den der Patient zuletzt gesehen und bestätigt hat.
- Der Buchungsweg zum Anbieter bleibt unverändert.

**Non-Goals:**
- Allgemeines Sprachverständnis im Fachagenten. Die Erkennung bleibt regelbasiert.
- Eigene A2UI-Komponenten. Der Basis-Katalog reicht für Karten mit Zeit-Schaltflächen.

## Decisions

**Ein Termin bleibt eine Option, die Praxis wird ein Merkmal.** `RecommendationOption` bekommt `practiceId` mit leerem Vorgabewert. Der Agent gruppiert nach `providerId` und `practiceId`; ohne Kennung bildet eine Option ihre eigene Gruppe. Das Feld ist im MCP-Schema optional. So bleiben gespeicherte Checkpoints lesbar und Anbieter ohne Kennung nutzbar. Verworfen:
- **Praxis mit verschachtelter Terminliste:** Das ändert `recommendations` in REST, MCP und A2A und den Buchungsweg, ohne dass der Patient mehr davon hat.
- **Nach dem Titel gruppieren:** Zwei Praxen mit gleichem Namen fielen zusammen, und ein Anzeigetext würde zum Schlüssel.

**Die gruppierte Reihenfolge ist die Reihenfolge der Liste.** `lastResults` wird nach frühestem Beginn der Praxis, dann nach Praxis, dann nach Beginn sortiert. Nummer, Textliste, Karten und `recommendations` folgen alle dieser einen Reihenfolge. Die Textliste nennt je Praxis eine Kopfzeile mit Name, Kosten und Anbieter und darunter die nummerierten Zeiten. Die erste Zeile lautet etwa „Ich habe 14 Zahnarzttermine in 4 Praxen gefunden:“. Sie bleibt allein aussagekräftig, denn mit Ansicht sieht das Modell nur sie.

**Eine Erkennung mit vier Ergebnissen.** Die Auswahl liefert nicht mehr Option oder `null`, sondern: Termin gefunden, Uhrzeit mehrdeutig (mit den Treffern), Uhrzeit nicht frei oder keine Auswahl genannt. Geprüft wird in dieser Reihenfolge:
1. Options-ID als ganzes Wort, ohne Rücksicht auf Groß- und Kleinschreibung.
2. Uhrzeit: `9:50`, `09:50`, `9.50 Uhr` und `9 Uhr`. Ein Punkt gilt nur mit „Uhr“ als Uhrzeit, sonst wäre „23.12.“ eine. Ist ein Termin vorgemerkt, zählt zuerst dessen Praxis.
3. Alleinstehende Nummer zwischen 1 und der Länge der Liste.

Eine genannte, aber nicht freie Uhrzeit fällt nicht auf die Nummer zurück. Sonst wählte „10 Uhr“ doch wieder Option 10.

**Vorrang bei offener Bestätigung.** Aus Erkennung und Zustimmung folgt genau ein Schritt:

| Nachricht | Schritt |
|---|---|
| nennt einen anderen Termin, auch mit „ja“ oder „nein“ | diesen vormerken, neu fragen |
| nennt eine mehrdeutige oder nicht freie Uhrzeit | nachfragen, Vormerkung bleibt |
| enthält eine Ablehnung | zurück zur Liste |
| enthält eine Zustimmung, ohne oder mit dem vorgemerkten Termin | buchen |
| alles andere | erneut um Bestätigung bitten |

Der Graph behält seine Knoten. Die Kante nach `buchen` prüft die vierte Zeile, `bestaetigen` behandelt den Rest. Verworfen: eine eigene Kante von der Bestätigung nach `auswaehlen`. Dieselbe Regel stünde dann in zwei Kantenbedingungen.

**Zustimmung als ganzes Wort.** Die Wörter und Wendungen von heute bleiben, verglichen wird mit Wortgrenzen, die Umlaute kennen. „jawohl“ und „bestätigen“ kommen dazu, weil sie bisher als Teiltreffer galten. Ablehnung schlägt Zustimmung: Eine Nachfrage zu viel ist harmloser als eine falsche Buchung.

**Klick mit `optionId`.** `select_option` trägt `{"optionId": "DPA-3"}`, und `AppointmentActions` macht daraus die ID als Text. Das funktioniert erst, weil die ID vor der Nummer geprüft wird. Verworfen: die Nummer behalten. Sie hängt an der Reihenfolge der Liste, die ID nicht. Die alte Form mit `number` entfällt. Ein Klick in einer Ansicht, die noch vor dem Update entstand, führt zur Bitte um eine Auswahl und bucht nichts.

**Oberfläche aus dem Basis-Katalog.** Je Praxis eine `Card` mit Text und Zeit-Schaltflächen in Zeilen von höchstens vier, weil `Row` nicht umbricht. Die Uhrzeit allein sagt einem Screenreader wenig, deshalb bekommt jede Schaltfläche ein Label mit Praxis und Uhrzeit. Die Bestätigung zeigt Praxis, Datum, Uhrzeit, Kosten und Anbieter, darunter „Andere Zeiten“, falls es welche gibt. Verworfen: `ChoicePicker` mit Chips. Er merkt sich die Wahl nur in der Ansicht und braucht einen zweiten Klick zum Absenden; außerdem passt ein `ChoicePicker` je Karte nicht zu genau einer Auswahl über alle Praxen.

**Verlauf für Hosts mit Ansicht kürzen.** Im Durchlauf in Claude Desktop schrieb das Modell nach der Augenarztsuche alle Praxen mit Zeiten und Nummern als Tabelle unter die Ansicht. `conversation_step` gab ihm nur die erste Zeile. In der Sitzung gab es aber drei Tool-Aufrufe mehr als Nachrichten und Klicks. Das Log nennt ihre Namen nicht; mit dem vollen Text und den Nummern kommt nur `get_conversation_state` in Frage. Der Orchestrator kürzt deshalb in jedem MCP-Ergebnis mit Verlauf die mehrzeiligen Antworten auf die erste Zeile und den Verweis auf die Ansicht, wenn der Client MCP Apps angekündigt hat. Vormerkung und Buchung sind einzeilig, das Modell kann sie also weiter nachprüfen. Verworfen:
- **Nur die Tool-Beschreibung ändern:** Hinweise dieser Art haben die Modelle in früheren Versuchen übergangen.
- **Gekürzt speichern:** REST und Clients ohne Ansicht brauchen die volle Liste.

**Mock-Daten.** Die Konfiguration führt je Anbieter eine Liste von Praxen mit Kennung, Name, Beschreibung, Kosten und Terminen aus ID und Uhrzeit. Je Fachgebiet kommen zwei besondere Fälle vor:
- eine Uhrzeit in zwei Praxen, damit sich die Rückfrage vorführen lässt,
- eine volle Stunde, damit sich „11 Uhr“ eingeben lässt.

Der früheste Termin bleibt `DPA-1` um 09:10 und `OPA-1` um 08:30, darauf baut der Smoke-Test.

## Risks / Trade-offs

- [Eine Zahl, die keine Auswahl meint, etwa „ja, für 2 Personen“, wechselt den vorgemerkten Termin] → Der Agent fragt danach erneut nach einer Bestätigung, es wird nichts Falsches gebucht.
- [Die Textliste wird mit 12 bis 16 Terminen lang] → Die Gruppierung hält sie lesbar. Mit Ansicht sieht das Modell sie nicht.
- [Eine längere Karte je Praxis macht die Ansicht im Host hoch] → Im Durchlauf in Claude Desktop prüfen. Die Optik ist eine spätere Phase.
- [Fragt der Patient im Chat nach den Praxen, kennt das Modell sie nicht] → Es verweist auf die Ansicht. Eine Uhrzeit oder Nummer kann der Patient trotzdem schreiben.
- [Auch eine mehrzeilige Rückfrage des Orchestrators wird im Verlauf gekürzt] → Das Modell hat sie im Ergebnis von `conversation_step` schon vollständig bekommen.
- [Das Modell formuliert die Uhrzeit des Patienten um, etwa „halb zehn“] → Wird nicht erkannt und führt zur Bitte um eine Auswahl. `userMessage` verlangt weiterhin den Wortlaut.
- [Clients, die sich auf die Sortierung nach Beginn verlassen] → Im Repository gibt es außer der Ausgabe im `a2a-playground` keinen; die Nummer entspricht weiter der Position in `recommendations`.

## Migration Plan

Mocks, Agenten und Orchestrator werden zusammen neu gebaut und gestartet, Claude Desktop danach ebenfalls. Offene Dialoge aus der Zeit davor lassen sich per Text fortsetzen: Ihre Optionen haben keine Praxis-Kennung und bilden je eine Gruppe. Ihre alten IDs können aber auf andere Zeiten zeigen, weil die Mocks neue IDs vergeben. Für die Vorführung daher eine neue Unterhaltung beginnen. Zurück geht es mit dem vorigen Stand aus Git.
