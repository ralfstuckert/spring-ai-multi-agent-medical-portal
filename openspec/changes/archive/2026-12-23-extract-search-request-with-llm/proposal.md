# Proposal

## Why

Der Fachagent erkennt Stadt und Datum mit festen Textmustern und liest dabei schon den Beispielsatz aus dem README falsch: Aus „Ich brauche morgen einen Zahnarzttermin in Berlin“ wird die Stadt „in Berlin“. Auch andere alltägliche Formulierungen passen nicht zu den Mustern, etwa „übermorgen“, „in München am Freitag“ oder ein bloßes „Berlin“ als Antwort auf die Frage nach der Stadt.

## What Changes

- **Stadt und Datum per Sprachmodell:** Solange eine der beiden Angaben fehlt, liest ein Sprachmodell sie aus der Nachricht. Relative Angaben wie „übermorgen“ oder „am Freitag“ rechnet es anhand des heutigen Datums um.
- **Kurze Antworten genügen:** Fragt das System nach der Stadt, reicht „Berlin“.
- **Angaben vor der Suche korrigieren:** Nennt der Patient vor der Suche eine andere Stadt oder ein anderes Datum, gilt die neue Angabe.
- **Vergangenes Datum:** Das System sucht nicht, sondern fragt nach einem neuen Datum.
- **Modell nicht erreichbar:** Das System sagt das und bittet, die Nachricht noch einmal zu schicken. Der Dialog bleibt erhalten.
- **BREAKING für den Betrieb:** Auch die Fachagenten brauchen `OPENAI_API_KEY`, wenn man sie ohne den Orchestrator startet.

Nicht enthalten:
- **Auswahl, Zustimmung und Ablehnung:** Sie bleiben bei festen Regeln. Ob gebucht wird, entscheidet nie ein Modell.
- **Stadt oder Datum nach der Suche ändern:** Das braucht weiterhin eine neue Unterhaltung.
- **Antworttexte vom Modell formulieren lassen.**
- **Weitere Wünsche verstehen,** etwa Uhrzeit oder Versicherung.

## Capabilities

### New Capabilities

Keine.

### Modified Capabilities

- `appointment-booking`: Stadt und Datum aus freiem Text erkennen, Verhalten bei vergangenem Datum und bei nicht erreichbarem Modell.

## Impact

- **`specialist-agent-core`:** Erkennung von Stadt und Datum, neue Abhängigkeit vom OpenAI-Starter von Spring AI.
- **`dentist-agent-service`, `ophthalmologist-agent-service`:** Modell und API-Key in der Konfiguration.
- **Laufzeit:** ein Modellaufruf mehr je Nachricht, solange Angaben fehlen. Klicks, Auswahl und Buchung kosten keinen.
- **Datenschutz:** Die Nachricht geht auch vom Fachagenten an OpenAI. Der Orchestrator schickt sie heute schon dorthin.
- **Skripte und Doku:** Hinweis zum API-Key in `scripts/demo-stack.sh` und `README.md`.
- **Unverändert:** Schnittstellen über REST, MCP und A2A, Oberfläche, App, Anbieter, Datenbank.
