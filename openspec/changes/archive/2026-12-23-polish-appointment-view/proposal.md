# Proposal

## Why

Die Terminansicht ist grau und besteht fast nur aus gleich großem Text. Zahnarzt und Augenarzt sehen gleich aus, obwohl die Vorführung gerade den Wechsel zwischen zwei Agenten zeigen soll. Beim Vormerken steht als Überschrift ein langer Satz mit interner ID und technischem Datum.

## What Changes

- **Icon je Fachgebiet:** Jede Ansicht zeigt neben der Überschrift einen Zahn oder ein Auge. So ist auf einen Blick klar, welcher Agent antwortet.
- **Icons für Angaben:** Zeit, Ort und die erfolgreiche Buchung bekommen ein Icon.
- **Überschriften:** Überschrift und Praxisname heben sich vom übrigen Text ab. Beim Vormerken steht dort „Passt dieser Termin?“ statt „Ich habe DPA-2 bei … um 2026-12-23 09:50 vorgemerkt …“.
- **Farben und Abstände:** Ein eigenes Farbschema mit Akzentfarbe, ruhigeren Karten und einheitlichen Abständen. Hell oder dunkel richtet sich nach dem Host.

Nicht enthalten:
- **Eigene Farbe je Fachgebiet:** A2UI 1.0 hat dafür kein eigenes Feld. Der Weg über Zusatzangaben folgt in einem eigenen Change.
- **Änderungen am Antworttext:** Modell und Clients ohne Ansicht bekommen denselben Text wie bisher.
- **Mehrere Tage zur Auswahl.**

## Capabilities

### New Capabilities

Keine.

### Modified Capabilities

- `appointment-ui`: Icon je Fachgebiet, kurze Überschrift beim Vormerken, Darstellung passend zu Hell und Dunkel des Hosts.

## Impact

- **`specialist-agent-core`:** Icons und Überschriften in der Oberfläche, neue optionale Einstellung für das Icon des Fachgebiets.
- **`dentist-agent-service`, `ophthalmologist-agent-service`:** Icon in der Konfiguration.
- **`a2ui-mcp-app`:** Farbschema, Überschriften und Hell/Dunkel. Keine neue Abhängigkeit.
- **Unverändert:** `orchestrator-service`, Anbieter, REST und die Tools für das Modell.
- **Doku:** `docs/a2ui-evaluation.md`.
