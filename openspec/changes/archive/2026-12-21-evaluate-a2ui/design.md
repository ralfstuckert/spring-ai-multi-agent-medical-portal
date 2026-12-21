## Context

Stand nach Phase 4: Die Fachagenten laufen als Graph hinter dem A2A-Server von Spring AI Agent 0.8.1 (A2A 1.0, HTTP+JSON) und antworten mit Text-Part und Daten-Part (`AgentReply`). Der Orchestrator ist der MCP-Server für ChatGPT und MCPJam; seine Tools sind direkt mit dem MCP-SDK 2.2.1 definiert.

Was die Recherche ergeben hat (Stand 21.12.2026):
- **A2UI 1.0** ist die aktuelle Spezifikation. Nachrichten: `createSurface`, `updateComponents`, `updateDataModel`, `deleteSurface`; Klicks kommen als `action` mit Name und Kontext zurück. Über A2A: Erweiterung `https://a2ui.org/a2a-extension/a2ui/v1.0`, Daten-Part mit `mimeType` `application/a2ui+json`, Ankündigung je Nachricht in `message.metadata.a2uiRendererCapabilities`, Basis-Katalog `https://a2ui.org/specification/v1_0/catalogs/basic/catalog.json`. SDKs für Agenten gibt es nicht für Java oder Kotlin; Web-Renderer gibt es als `@a2ui/lit`.
- **MCP Apps:** Ein Tool nennt in `_meta.ui.resourceUri` eine Ressource `ui://…` vom Typ `text/html;profile=mcp-app`. Der Host zeigt sie in einem abgeschotteten iframe, schickt ihr das Tool-Ergebnis (`ui/notifications/tool-result`) und reicht ihre `tools/call` an den Server weiter, sofern das Tool für die App sichtbar ist (`_meta.ui.visibility`). Externe Skripte sind ohne CSP-Freigabe gesperrt. Clients kündigen MCP Apps bei der Initialisierung unter den Erweiterungen an. ChatGPT, Claude, VS Code und MCPJam unterstützen MCP Apps; ChatGPT kennt zusätzlich den älteren Alias `_meta["openai/outputTemplate"]`.
- **A2UI in einer MCP App** (offizielle Anleitung von A2UI): Das Tool-Ergebnis trägt die A2UI-Nachrichten als eingebettete Ressource (`a2ui://…`, `application/a2ui+json`) in `content`. Die HTML-Seite bündelt `@a2ui/lit` und `@modelcontextprotocol/ext-apps` zu einer Datei; Klicks ruft sie als Tool beim Server auf.
- Der MCP-SDK 2.2.1 bietet `_meta` an Tools und Ergebnissen, Ressourcen und die Erweiterungen in den Client-Fähigkeiten. Der A2A-Server von Spring AI Agent gibt dem Graph nur die Parts einer Nachricht, nicht ihre Metadaten.

```
Patient ─ ChatGPT / MCPJam ─MCP─ Orchestrator ─A2A─ Fachagent
             │  iframe: MCP App mit A2UI-Renderer      │
             └──── tools/call (Klick) ──→ Orchestrator ─A2A (action)→ Fachagent
```

## Goals / Non-Goals

**Goals:**
- A2UI läuft vom Fachagenten bis in den MCP-Host; der Orchestrator reicht nur durch.
- Ohne MCP Apps beim Client verhält sich alles wie in Phase 4.

**Non-Goals:**
- Kein Umbau des Dialog-Graphs: Die Oberfläche entsteht aus der `AgentReply`, Klicks werden zu Text.
- Keine Prüfung gegen die JSON-Schemas von A2UI im Build; Prüfung ist die Darstellung im echten Host.

## Decisions

### Die Fachagenten bauen die Oberfläche
Der Agent kennt Optionen, Phase und Buchung und beschreibt daraus die Oberfläche. So ist A2UI gedacht, und nur so sagt die Bewertung etwas über A2UI zwischen Agenten aus. Alternative: Die MCP App baut die Oberfläche selbst aus den Daten (Variante „reine MCP App“). Einfacher, aber ohne A2UI; sie kommt in der Bewertung als Vergleich vor.

### A2UI-Nachrichten selbst erzeugen
Ohne JVM-SDK erzeugt ein Baustein in `specialist-agent-core` je Antwort ein `createSurface` mit Basis-Katalog, Komponenten und Datenmodell, Surface-ID je Task. Nur Standardkomponenten (Text, Card, Column, Row, Button). Welche genau, klärt der Spike am echten Renderer.

### Ankündigung über einen eigenen AgentExecutor
Ein dünner `AgentExecutor` vor dem `AgentExecutorAdapter` liest `a2uiRendererCapabilities` aus den Metadaten der Nachricht. Nennt sie den Basis-Katalog, hängt er einen internen Daten-Part an die Parts an, den der Graph als „Oberfläche erwünscht“ liest. Alternative ThreadLocal oder Run-Attribute: Der Graph läuft nicht sicher im Thread des Aufrufs, und Spring AI Agent bietet für Metadaten keinen Weg.

### Klicks als Text
Ein `action`-Teil wird beim Empfang übersetzt: `select_option` mit `{"number": n}` → "n", `confirm_booking` → "ja", `decline_booking` → "nein". Damit gelten alle bisherigen Regeln, Neustarts eingeschlossen.

### Orchestrator als Lieferant der MCP App
- `conversation_step` erhält `_meta.ui.resourceUri = ui://medical-portal/appointment` und denselben Wert unter `openai/outputTemplate` für ChatGPT. Der MCP-Server meldet die Ressourcen-Fähigkeit und liefert die HTML-Seite unter dieser URI.
- Hat der Client bei der Initialisierung MCP Apps angekündigt, kündigt der Orchestrator den Fachagenten A2UI an und legt deren A2UI-Nachrichten als eingebettete Ressource ins Tool-Ergebnis. `structuredContent` erhält die bisherigen Felder samt `conversationId`, damit die App weiß, wohin Klicks gehen.
- Neues Tool `conversation_action` (`_meta.ui.visibility = ["app"]`) mit `conversationId`, Name und Kontext des Klicks: Der Orchestrator leitet ihn ohne LLM-Routing an den zugewiesenen Agenten und schreibt die gleichwertige Eingabe als Patientennachricht in den Verlauf.
- REST und SSE bleiben unverändert.

### Neues Modul `a2ui-mcp-app` mit Vite-Build
Die Seite (TypeScript, `@a2ui/lit`, `@modelcontextprotocol/ext-apps`) wird mit Vite und `vite-plugin-singlefile` zu einer HTML-Datei gebaut. Das `frontend-maven-plugin` lädt Node und npm in das Modul und führt `npm ci` und den Build aus; Versionen stehen fest in `package-lock.json`. Das Ergebnis liegt als Ressource im JAR des Moduls, das der Orchestrator einbindet.
- Alternative CDN mit CSP-Freigabe (`resourceDomains`): kein Node-Build, aber laut Anleitung in mehreren Hosts unzuverlässig, und jede Freigabe externer Domains ist ein Risiko.
- Alternative: gebaute HTML-Datei einchecken. Spart Node im Build, aber Quelle und Ergebnis laufen auseinander.

### Prüfung mit MCPJam
MCPJam emuliert MCP Apps und ChatGPT-Apps lokal. Ich starte es per `npx @mcpjam/inspector` und buche in der Browser-Ansicht per Klick. ChatGPT braucht eine öffentliche HTTPS-Adresse; diesen Schritt machst du bei Bedarf selbst über einen Tunnel.

### Bewertung als eigenes Dokument
`docs/a2ui-evaluation.md` entsteht zum Schluss mit den Ergebnissen.

## Risks / Trade-offs

- [A2UI 1.0 und MCP Apps sind jung; Renderer, Hosts und Doku weichen ab] → Spike am Anfang: eine handgeschriebene A2UI-Oberfläche als MCP App vom Orchestrator in MCPJam darstellen und einen Klick am Server ankommen lassen. Scheitert er, halte ich an und melde mich.
- [Node und npm im Maven-Build] → Nur im neuen Modul, Versionen fest; Downloads aus Node-Distribution und npm-Registry kommen neu hinzu.
- [Eigener AgentExecutor greift in den A2A-Server ein] → Er setzt nur vor dem Adapter an; die Vertragstests aus Phase 4 laufen unverändert.
- [ChatGPT verhält sich anders als MCPJam] → Alias `openai/outputTemplate`; der Test in ChatGPT bleibt ein optionaler Schritt von dir, die Bewertung hält fest, was geprüft ist.
- [A2UI-JSON im Tool-Ergebnis vergrößert den Kontext des Sprachmodells] → Nur bei Clients mit MCP Apps; die Bewertung misst den Umfang.

## Migration Plan

Keine Migrationen. Ohne MCP Apps beim Client keine geänderten Ergebnisse. Rückbau durch Entfernen des Prototyps; die Bewertung bleibt.
