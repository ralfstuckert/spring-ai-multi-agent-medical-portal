# Revidierter Plan: Spring-AI-A2A Multi-Agent-System mit unabhängiger Fachteam-Testbarkeit

## Zusammenfassung

- Monorepo mit Maven und Kotlin auf **Java 25**, **Spring Boot 4.0.1** und **Spring AI 2.0.0-M2**.
- Kotlin bleibt auf der von Spring Boot 4 verwalteten **2.2.x-Baseline**; **Kotlin 2.3.20 wird bewusst nicht als Projektstandard erzwungen**, um das Integrationsrisiko mit Spring AI `2.0.0-M2` und der Community-A2A-Integration niedrig zu halten.
- Zielsystem mit `orchestrator-service`, `travel-agent-service`, `medical-agent-service` sowie vier Mock-MCP-Servern für Flug, Zug, Zahnarzt und Augenarzt.
- A2A wird auf Basis des neuen **Spring-AI-A2A-Integrationsprojekts** umgesetzt:
- A2A-Server über `org.springaicommunity:spring-ai-a2a-server-autoconfigure:0.2.0`
- A2A-Client im Orchestrator über `io.github.a2asdk:a2a-java-sdk-client:0.3.3.Final`
- Der Orchestrator ist zusätzlich ein **Remote-MCP-Server** für ChatGPT-App-/Developer-Mode-Nutzung.
- Für die unabhängige Entwicklung der Fachagenten wird **kein eigener MCP-Server pro Fachagent als Standard** vorgesehen. Die Primärschnittstelle der Fachagenten bleibt **A2A**.

```mermaid
flowchart LR
  User["Kunde<br/>REST + SSE"] --> Orch["orchestrator-service<br/>OpenAI + MCP Server + A2A Client"]
  ChatGPT["ChatGPT<br/>Remote MCP App"] <--> Orch

  Orch <--> |"A2A HTTP+JSON"| Travel["travel-agent-service<br/>A2A Server"]
  Orch <--> |"A2A HTTP+JSON"| Medical["medical-agent-service<br/>A2A Server"]

  Playground["A2A Playground<br/>CLI/Web Dev Tool"] --> Travel
  Playground --> Medical

  Travel <--> Flight["flight-mcp-mock"]
  Travel <--> Train["train-mcp-mock"]
  Medical <--> Dentist["dentist-mcp-mock"]
  Medical <--> Eye["eye-mcp-mock"]

  Orch --> PG["PostgreSQL"]
  Travel --> PG
  Medical --> PG
```

## Architektur

- `orchestrator-service` ist der einzige produktive Kundeneinstieg und übernimmt Gesprächsführung, Routing und Conversation-Management.
- `travel-agent-service` und `medical-agent-service` werden als eigenständige A2A-Server exponiert, jeweils mit `AgentCard` unter `/.well-known/agent-card.json` sowie den standardisierten A2A-HTTP-Endpunkten unter `/v1/...`.
- Der Orchestrator registriert A2A-Aufrufe als Spring-AI-Tool und delegiert Nutzerturns an genau einen Fachagenten.
- Die Fachagenten binden ihre jeweiligen Mock-MCP-Server über Spring-AI-MCP-Clients an und führen Suche/Buchung nur innerhalb ihres Fachkontexts aus.
- Persistenz läuft über Postgres mit getrennten Schemas für Orchestrator, Travel und Medical.
- Der Orchestrator-MCP-Server läuft in V1 ohne Authentifizierung und wird für ChatGPT Developer Mode auf **Streamable HTTP** ausgelegt.

## Team-Schnitt und unabhängige Testbarkeit

- Teamzuschnitt:
- Orchestrator-Team besitzt `orchestrator-service`, `shared-kernel`, MCP-Integration und systemweite End-to-End-Tests.
- Travel-Team besitzt `travel-agent-service`, `flight-mcp-mock`, `train-mcp-mock` und die zugehörigen Fachtests.
- Medical-Team besitzt `medical-agent-service`, `dentist-mcp-mock`, `eye-mcp-mock` und die zugehörigen Fachtests.
- Primärvertrag der Fachagenten ist **A2A**, nicht MCP. Das ist die Schnittstelle, die auch der Orchestrator im Echtbetrieb verwendet.
- Für unabhängige manuelle Dialogtests wird ein separates Modul `a2a-playground` vorgesehen:
- Dev-CLI oder kleine lokale Web-UI
- kann gegen eine konfigurierte Agent-URL direkt chatten
- lädt die `AgentCard`
- sendet A2A-Nachrichten
- zeigt Verlauf, Status und Rohantworten
- Für unabhängige automatisierte Tests bekommt jedes Fachteam:
- wiederverwendbare **A2A-Contract-Tests** gegen den eigenen Agenten
- **Golden-Dialog-Tests** mit typischen Fachdialogen
- **Mock-MCP-Integrationstests** für Such- und Buchungsflows
- Eigene MCP-Server pro Fachagent werden **nicht standardmäßig** eingeplant, weil sie eine zweite öffentliche Schnittstelle erzeugen und Pflege-/Drift-Kosten erhöhen.
- Optionaler Erweiterungspfad:
- Falls ein Fachbereich später direkte ChatGPT-Tests benötigt, kann ein **dev-only MCP-Facade-Modul** pro Fachagent ergänzt werden.
- Diese MCP-Fassade wäre nur ein Testadapter vor dem A2A-Agenten, nicht die fachliche Primärschnittstelle.

## Öffentliche Schnittstellen und Verträge

- Orchestrator REST/SSE:
- `POST /api/conversations`
- `POST /api/conversations/{conversationId}/messages`
- `GET /api/conversations/{conversationId}/events`
- Orchestrator MCP:
- `conversation_step(conversationId?, userMessage)`
- `get_conversation_state(conversationId)`
- `cancel_conversation(conversationId)`
- A2A-Fachagenten:
- `GET /.well-known/agent-card.json`
- `GET /v1/card`
- `POST /v1/message:send`
- A2A-Nachrichteninhalt bleibt in V1 textzentriert, mit standardisiertem Envelope:
- `conversationId`
- `latestUserMessage`
- `workflowState`
- `knownFacts`
- `channel`
- Mock-MCP-Tools:
- Travel: `search_flights`, `book_flight`, `search_trains`, `book_train`
- Medical: `search_dentist_appointments`, `book_dentist_appointment`, `search_eye_appointments`, `book_eye_appointment`

## Testplan

- Unit-Tests für Routing, Workflowzustände, Bestätigungslogik und Themenwechsel.
- A2A-Contract-Tests für `travel-agent-service` und `medical-agent-service`, inklusive AgentCard-Discovery und standardisiertem `/v1/message:send`-Aufruf.
- Fachteam-spezifische Golden-Dialog-Tests:
- Travel: Flug- und Zugdialoge mit Rückfragen, Auswahl und Bestätigung.
- Medical: Zahnarzt- und Augenarztdialoge mit Rückfragen, Auswahl und Bestätigung.
- Integrationstests der Fachagenten gegen ihre Mock-MCP-Server.
- Systemweite End-to-End-Tests über den Orchestrator für REST/SSE und MCP.
- Wiederanlauftests mit persistiertem Gesprächszustand.
- Manuelle Tests über `a2a-playground` für beide Fachteams ohne Orchestrator.
- Akzeptanzkriterium für Teamautonomie:
- Jedes Fachteam kann seinen Agenten vollständig lokal starten, direkt per A2A ansprechen, gegen seine Mock-MCP-Server testen und ohne Orchestrator validieren.

## Annahmen und Defaults

- Die neue Spring-AI-A2A-Integration wird bewusst als Grundlage akzeptiert, obwohl sie auf Community-/Milestone-Basis liegt.
- Zielruntime ist **Java 25 LTS**.
- Kotlin folgt der von **Spring Boot 4** verwalteten **2.2.x-Baseline**; es wird **kein globaler Override auf Kotlin 2.3.20** gesetzt.
- Falls später ein Upgrade auf Kotlin 2.3.x gewünscht ist, erfolgt das erst nach einem separaten Kompatibilitäts-Check für Spring Boot, Spring AI, `spring-ai-a2a`, Kotlin-Maven-Plugin und Test-Tooling.
- Die Fachagenten bleiben produktiv ausschließlich A2A-exponiert.
- MCP bleibt produktiv nur am Orchestrator.
- Ein eigener MCP-Server pro Fachagent ist nur eine optionale spätere Test- oder Demo-Erweiterung.
- `a2a-playground` ist Teil des Zielbilds und kein Nice-to-have, damit die beiden Fachbereiche unabhängig entwickeln und testen können.

## Quellen

- [Spring Blog: Spring AI Agentic Patterns (Part 5): A2A Integration](https://spring.io/blog/2026/01/29/spring-ai-agentic-patterns-a2a-integration/)
- [Spring AI MCP Reference](https://docs.spring.io/spring-ai/reference/api/mcp/mcp-overview.html)
- [OpenAI MCP for ChatGPT Apps](https://developers.openai.com/api/docs/mcp)
- [OpenAI ChatGPT Developer Mode](https://developers.openai.com/api/docs/guides/developer-mode)
