## Why

Seit Phase 6 geht jeder Klick in der Terminansicht als Nachricht des Patienten über das Modell des Hosts. Das Modell kennt so jeden Schritt, aber jeder Klick kostet eine Modellrunde, und jede Antwort hängt eine neue Ansicht unten an den Chat. Die alte bleibt gesperrt stehen. Das wirkt nicht wie eine Oberfläche, sondern wie ein Protokoll.

Ein Versuch in Claude Desktop hat den Weg belegt, den MCP Apps dafür vorsieht:
- Ein Klick geht per Tool-Aufruf aus der App an das Portal, die Ansicht ändert sich an Ort und Stelle.
- Danach meldet die App den neuen Stand per `ui/update-model-context`. Claude gibt ihn mit der nächsten Nachricht ans Modell. Das Modell kannte die Buchung und prüfte sie im Portal nach.

Dabei zeigte sich auch: Claude reicht eine A2UI-Ressource im `content` nicht an die App weiter, sondern ersetzt sie durch einen Platzhaltertext. Die App sieht die Oberfläche nur, wenn sie in `_meta` des Tool-Ergebnisses liegt. So bevorzugt es auch die A2UI-Erweiterung für MCP.

## What Changes

- **Oberfläche nur in `_meta`:** Hat der Client MCP Apps angekündigt, trägt das Tool-Ergebnis die A2UI-Nachrichten in `_meta["org.a2ui/ui"].messages`. Die eingebettete Ressource im `content` entfällt, denn Claude Desktop gibt sie dem Modell statt der App.
- **Klick über ein Tool nur für die App:** Das Tool `conversation_action` kommt zurück. Nur die App sieht es, es leitet den Klick ohne erneutes Routing an den zugewiesenen Fachagenten. Die App zeigt die Antwort in derselben Ansicht.
- **Modell per Kontext:** Nach jedem Klick meldet die App den Antworttext des Fachagenten per `ui/update-model-context`. Ohne diese Fähigkeit beim Host bleibt die Ansicht bedienbar, das Modell erfährt dann nichts.
- **Zurückbauen aus Phase 6:** Klicks per `ui/message`, das Feld `message` an den Schaltflächen und die Sperre nach einem Klick entfallen.
- **Keine doppelte Liste:** Liegt eine Oberfläche im Tool-Ergebnis, sieht das Modell statt der Optionen nur die erste Zeile der Antwort und einen Verweis auf die Ansicht. Der Verlauf behält die volle Antwort.
- **Vorführung in Claude Desktop:** Das README beschreibt Claude Desktop, lokal eingebunden über `mcp-remote`, als Host der Vorführung. MCPJam bleibt als Werkzeug zum Prüfen, mit seiner Grenze beim Modellkontext. Das Architekturbild zeigt den neuen Weg des Klicks.
- **Bewertung:** `docs/a2ui-evaluation.md` vergleicht die Hosts mit den belegten Ergebnissen und beschreibt den Weg zu diesem Entwurf.

Nicht enthalten:
- **Das reservierte Tool `a2ui_action` der A2UI-Erweiterung:** Es setzt die ausgehandelte Erweiterung `org.a2ui/ui` voraus, und kein Host kann sie heute.
- **Der Test in ChatGPT.**
- **Änderungen an A2A und an der Dialoglogik der Fachagenten.**

## Capabilities

### New Capabilities

Keine.

### Modified Capabilities

- `appointment-ui`: Die Oberfläche kommt nur noch über `_meta`, nicht mehr als Ressource mit Zielgruppe `user` (neue Anforderung, „A2UI nur für den Nutzer bestimmt“ entfällt, „Oberfläche als MCP App ausliefern“ bleibt unverändert). Das Modell sieht bei einer Ansicht nur eine Zusammenfassung. Klicks gehen per Tool aus der App und ändern die Ansicht an Ort und Stelle. Das Modell erfährt den Stand über den Modellkontext statt über Nachrichten des Patienten.

## Impact

- **`orchestrator-service`:**
  - `conversation_action` mit `visibility: ["app"]` und der Klickweg zum zugewiesenen Agenten kommen zurück, ebenso `sendAction` im A2A-Client. Den Stand dafür gibt es schon aus Phase 5.
  - Das Tool-Ergebnis bekommt `_meta` und einen gekürzten Antworttext, wenn es eine Oberfläche enthält.
- **`a2ui-mcp-app`:** Klick per `callServerTool`, Darstellung an Ort und Stelle, `updateModelContext`, Lesen aus `_meta`.
- **`shared-kernel`, `specialist-agent-core`:** Das Feld `message` an den Schaltflächen entfällt.
- **Doku:** `README.md`, `docs/a2ui-evaluation.md`, `docs/medical-services-portal-architecture-plan.md`, `docs/medical-portal-architecture.mmd`.
- **MCP:** `tools/list` enthält wieder `conversation_action`. Hosts mit MCP Apps zeigen es dem Modell nicht.
- **Laufzeit:** Claude Desktop mit `mcp-remote` (per `npx`) als Host der Vorführung.
