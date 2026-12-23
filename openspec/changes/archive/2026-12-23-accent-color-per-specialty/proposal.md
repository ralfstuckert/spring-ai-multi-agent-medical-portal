# Proposal

## Why

Zahnarzt und Augenarzt unterscheiden sich in der Ansicht nur durch ein kleines Icon. Beim Blättern im Chat fällt der Wechsel zwischen den beiden Agenten erst auf, wenn man die Überschrift liest. Eine eigene Farbe macht ihn sofort sichtbar.

## What Changes

- **Farbe je Fachgebiet:** Schaltflächen und Icons erscheinen beim Zahnarzt in Blaugrün wie bisher, beim Augenarzt in Violett, jeweils in hell und dunkel.
- **Farbton vom Agenten:** Jeder Fachagent schickt seinen Farbton mit der Oberfläche mit, so wie heute sein Icon.

Nicht enthalten:
- **Freie Farbwahl durch den Agenten:** Er bestimmt nur den Farbton. Helligkeit und Sättigung legt die App fest, damit alles lesbar bleibt.
- **Farbe als einziges Merkmal:** Icon und Text bleiben.

## Capabilities

### New Capabilities

Keine.

### Modified Capabilities

- `appointment-ui`: Die Akzentfarbe der Ansicht richtet sich nach dem Farbton des Fachagenten.

## Impact

- **`shared-kernel`:** Schlüssel der Zusatzangabe.
- **`specialist-agent-core`:** Optionale Einstellung für den Farbton, Zusatzangabe an der Oberfläche.
- **`dentist-agent-service`, `ophthalmologist-agent-service`:** Farbton in der Konfiguration.
- **`a2ui-mcp-app`:** Farbschema aus dem Farbton abgeleitet.
- **Unverändert:** `orchestrator-service`, Anbieter, REST und die Tools für das Modell. Keine neue Abhängigkeit.
- **Doku:** `docs/a2ui-evaluation.md`.
