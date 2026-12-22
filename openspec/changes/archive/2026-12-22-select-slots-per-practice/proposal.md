# Proposal

## Why

In der Demo hat jede Praxis genau einen Termin. Wer eine andere Zeit möchte, landet über „Andere Option“ wieder in der Gesamtliste und muss die Praxis wechseln. Mit mehreren Zeiten je Praxis wird die Auswahl realistischer, und die Oberfläche kann zeigen, was sie einem Text voraushat.

Mehr Termine machen zugleich zwei Schwächen der Texteingabe spürbar: „10:20“ gilt ab zehn Terminen als Option 10, und „lieber im Januar“ bucht den vorgemerkten Termin, weil „ja“ darin steckt.

## What Changes

- **Mehrere Zeiten je Praxis:** Jeder Provider-Mock bietet zu jeder Praxis drei bis vier Zeiten an. Jede Zeit bleibt ein eigener Termin mit eigener ID und nennt zusätzlich ihre Praxis.
- **Eine Karte je Praxis:** Die Ansicht zeigt je Praxis eine Karte mit den freien Zeiten als Schaltflächen. Ein Klick auf eine Zeit merkt sie vor.
- **Zeit wechseln vor der Buchung:** Die Bestätigung zeigt auch die anderen Zeiten derselben Praxis. Ein Klick oder eine Texteingabe wechselt den vorgemerkten Termin. „Andere Praxis“ führt zur Übersicht zurück. Gebucht wird weiterhin erst nach Bestätigung.
- **Klick mit Termin-ID:** Ein Klick auf eine Zeit schickt die ID des Termins statt seiner Nummer in der Liste.
- **Liste nach Praxis gruppiert:** Die Textantwort gruppiert die Termine nach Praxis und nummeriert sie durchgehend. Bisher war sie nur nach Beginn sortiert.
- **Uhrzeit als Eingabe:** „09:50“ oder „11 Uhr“ wählt den Termin zu dieser Zeit. Passen mehrere Praxen, fragt der Agent nach.
- **Eindeutige Zustimmung:** „ja“ und „nein“ zählen nur als ganze Wörter. Eine Ablehnung oder ein anderer genannter Termin hat Vorrang vor einer Zustimmung.
- **Verlauf ohne doppelte Liste:** Zeigt der MCP-Host Ansichten, kürzt das Portal lange Antworten auch im Verlauf, den `get_conversation_state` und `cancel_conversation` liefern. Claude Desktop schrieb die Praxen sonst als Tabelle unter die Ansicht.

Nicht enthalten:
- **Kalendereintrag** als Download oder QR-Code, samt Dauer, Adresse und Zeit in der Buchungskarte. Das ist die nächste Phase.
- **Neue Optik** der Ansicht über die Karten hinaus.
- **Mehrere Tage** in einer Suche und **mehrere Buchungen** auf einmal.
- **Belegung in den Mocks:** Ein gebuchter Termin erscheint bei der nächsten Suche weiterhin.

## Capabilities

### New Capabilities

Keine.

### Modified Capabilities

- `appointment-booking`: Die Liste ist nach Praxis gruppiert. Ein Termin lässt sich auch über seine Uhrzeit wählen und vor der Bestätigung wechseln. Zustimmung und Ablehnung werden nur als ganze Wörter erkannt.
- `appointment-ui`: Eine Karte je Praxis mit ihren Zeiten, andere Zeiten der Praxis in der Bestätigung, Klick mit Termin-ID, Schaltflächen „Termin buchen“ und „Andere Praxis“. Der Verlauf in Tool-Ergebnissen ist für Hosts mit Ansicht gekürzt.

## Impact

- **`shared-kernel`:** `RecommendationOption` und sein MCP-Schema bekommen eine optionale Praxis-Kennung. Die Aktion `select_option` trägt `optionId` statt `number`.
- **`provider-mcp-mock`:** Konfiguration nach Praxen mit Zeiten, neue Termin-IDs. `DPA-1`, `DPB-1`, `OPA-1` und `OPB-1` behalten Praxis und Zeit.
- **`specialist-agent-core`:** Gruppierung, Textliste, Erkennung der Auswahl, Wechsel bei offener Bestätigung und Oberfläche. Der Dialoggraph behält seine Knoten.
- **`orchestrator-service`:** Gekürzter Verlauf in den MCP-Tools für Clients mit MCP Apps; der Test des Klickwegs nutzt den neuen Kontext.
- **`a2ui-mcp-app`:** Keine Änderung.
- **Schnittstellen:** REST, MCP und A2A behalten ihre Form, `recommendations` enthält mehr Einträge und ein zusätzliches Feld.
- **Doku:** `README.md`, `docs/a2ui-evaluation.md` und `docs/medical-services-portal-architecture-plan.md`.
