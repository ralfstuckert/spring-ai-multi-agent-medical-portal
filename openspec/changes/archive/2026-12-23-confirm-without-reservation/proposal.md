# Proposal

## Why

Schreibt ein Patient bei einem vorgemerkten Termin „ja, aber lieber im Januar“, bucht das System den vorgemerkten Termin. Es prüft nur, ob ein „ja“ vorkommt und keine andere Uhrzeit, Nummer oder Options-ID. Eine Buchung gegen den Wunsch des Patienten ist der teuerste Fehler, den der Dialog machen kann.

## What Changes

- **„Ja, aber …“ bucht nicht mehr:** Enthält die Zustimmung einen Vorbehalt oder einen anderen Tag, fragt das System nach. Der Termin bleibt vorgemerkt.
- **Rückfrage nennt den Termin:** Sie sagt, dass noch nichts gebucht ist, und nennt Praxis, Datum und Uhrzeit des vorgemerkten Termins.
- **Einfache Zustimmung bleibt:** „ja“, „ja, den um 09:10“ oder „ja, den Termin morgen“ buchen weiterhin sofort, wenn die Angaben zum vorgemerkten Termin passen.

Nicht enthalten:
- **Suche an einem anderen Tag im laufenden Dialog:** Datum und Stadt stehen nach der Suche fest. Das wäre ein eigener Change.
- **Freie Texte mit einem Sprachmodell deuten.**

## Capabilities

### New Capabilities

Keine.

### Modified Capabilities

- `appointment-booking`: Zustimmung mit Vorbehalt oder anderem Tag führt zu einer Rückfrage statt zur Buchung.

## Impact

- **`specialist-agent-core`:** Erkennung der Zustimmung und Text der Rückfrage.
- **Unverändert:** Klicks in der Ansicht, Orchestrator, Anbieter, App und Schnittstellen.
