## Why

Patienten nutzen das Portal über ChatGPT oder MCPJam als MCP-Client. Dort sehen sie heute nur Text, auch für Terminlisten und Bestätigungen. Seit Phase 4 sprechen die Fachagenten A2A 1.0; A2UI 1.0 lässt einen Agenten über A2A eine deklarative Oberfläche schicken. ChatGPT und MCPJam stellen A2UI nicht selbst dar, wohl aber MCP Apps: HTML-Oberflächen, die der MCP-Server liefert und der Host im Chat anzeigt. Eine MCP App mit eingebautem A2UI-Renderer bringt die Oberfläche der Fachagenten in beide Clients. Diese Phase erprobt das und bewertet, ob es sich lohnt.

## What Changes

- **Fachagenten liefern A2UI über A2A:** zur Terminliste, zur vorgemerkten Option und zur Buchung eine A2UI-Oberfläche, nur wenn der Aufrufer das ankündigt. Ein Klick (Option wählen, buchen, ablehnen) wirkt wie die entsprechende Texteingabe.
- **Orchestrator liefert eine MCP App:**
  - Das Tool `conversation_step` verweist auf eine UI-Ressource (`ui://…`). Diese HTML-Seite enthält den A2UI-Renderer und stellt die Oberfläche im Host dar.
  - Unterstützt der MCP-Client MCP Apps, kündigt der Orchestrator A2UI bei den Fachagenten an und legt deren Oberfläche ins Tool-Ergebnis.
  - Ein neues Tool, das nur die App aufrufen darf, leitet Klicks ohne erneutes Routing an den zugewiesenen Fachagenten.
- **Neues Build-Modul für die App:** Die HTML-Seite wird mit npm und Vite zu einer einzigen Datei gebaut, weil die Hosts externe Skripte im iframe sperren. Maven stößt den Build an.
- **Bewertung** (`docs/a2ui-evaluation.md`): Erfahrungen aus dem Prototyp, Verhalten in MCPJam und ChatGPT, Aufwand, Alternativen (reine MCP App ohne A2UI, A2UI nativ über MCP) und Empfehlung.
- Kein Bruch: Clients ohne MCP Apps und alle REST-Aufrufe verhalten sich wie in Phase 4.

Nicht enthalten: A2UI über REST oder SSE, A2UI nativ über die MCP-Bindung (`a2ui://`) ohne iframe, eigene Komponenten-Kataloge, die Veröffentlichung als ChatGPT-App.

## Capabilities

### New Capabilities
- `appointment-ui`: Der Buchungsdialog als A2UI-Oberfläche – Ankündigung, Oberflächen je Dialogschritt, Klicks als Eingaben und die Auslieferung als MCP App an MCP-Hosts.

### Modified Capabilities
(keine)

## Impact

- `specialist-agent-core`: Agent-Card nennt die A2UI-Erweiterung; Oberflächen aus der `AgentReply`; Klicks als Eingaben; ein eigener `AgentExecutor` vor dem Adapter von Spring AI Agent.
- `shared-kernel`: A2UI-Teile, Ankündigung und Klicks im A2A-Protokoll und im `A2aRestClient`.
- `orchestrator-service`: UI-Ressource, Metadaten am Tool, neues Tool für Klicks, Ressourcen-Fähigkeit des MCP-Servers.
- Neues Modul `a2ui-mcp-app`: Quellen der HTML-Seite; Build mit Node, npm und Vite über Maven. Neue Bezugsquellen im Build: Node-Distribution und npm-Registry (Pakete `@a2ui/lit`, `@modelcontextprotocol/ext-apps`, `vite`), Versionen fest über eine Lock-Datei.
- Prüfung mit MCPJam (lokal per `npx`), ChatGPT optional über einen öffentlichen Tunnel durch dich.
