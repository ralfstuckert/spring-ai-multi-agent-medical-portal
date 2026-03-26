# Multi-Agent Architecture Actual Plan

Dieses Dokument beschreibt den tatsächlich implementierten Stand des Repos als Ergänzung zu [docs/multi-agent-architecture-plan.md](/Users/rst/git/rst-spring-ai-multi-agent/docs/multi-agent-architecture-plan.md).

## Aktueller Architekturstand

- `orchestrator-service` ist ein echter LLM-gesteuerter Orchestrator auf Basis von Spring AI und OpenAI.
- Der Orchestrator kennt keine festen Fachdomänen mehr wie `TRAVEL` oder `MEDICAL`; er wählt Downstream-Agenten ausschließlich anhand ihrer A2A-Agent-Cards.
- Der Orchestrator exponiert drei Kundenschnittstellen:
  - REST für Conversation-Start und User-Turns
  - SSE für Live-Updates einer bestehenden Unterhaltung
  - MCP für ChatGPT-/Developer-Mode-Nutzung
- Die Delegation vom Orchestrator zu den Business-Agenten erfolgt über den A2A-Java-SDK-Standard via HTTP+JSON.
- `travel-agent-service` und `medical-agent-service` exponieren standardisierte A2A-HTTP-Endpunkte, werden aber nicht über Spring-AI-A2A-Autokonfiguration bereitgestellt.
- Die vier Backend-Mocks sind echte MCP-Server; nur deren Such- und Buchungslogik bleibt deterministisch gemockt.
- Conversation-State und Fach-Session-State werden in PostgreSQL mit getrennten Schemas persistiert.

## Architektur

```mermaid
flowchart LR
    User["Kunde<br/>REST / SSE / MCP"] --> Orch["orchestrator-service<br/>Spring AI + OpenAI<br/>REST / SSE / MCP<br/>A2A SDK Client"]
    Orch -->|A2A HTTP+JSON| Travel["travel-agent-service<br/>Spring MVC + A2A SDK Wire"]
    Orch -->|A2A HTTP+JSON| Medical["medical-agent-service<br/>Spring MVC + A2A SDK Wire"]
    Travel -->|MCP| Flight["flight-mcp-mock"]
    Travel -->|MCP| Train["train-mcp-mock"]
    Medical -->|MCP| Dentist["dentist-mcp-mock"]
    Medical -->|MCP| Eye["eye-mcp-mock"]
    Orch --> Pg1[("Postgres schema orchestrator")]
    Travel --> Pg2[("Postgres schema travel")]
    Medical --> Pg3[("Postgres schema medical")]
```

## Protokollgrenzen

- Kunde -> Orchestrator:
  - `POST /api/conversations`
  - `POST /api/conversations/{conversationId}/messages`
  - `GET /api/conversations/{conversationId}/events`
  - MCP unter `/mcp`
- Orchestrator -> Business-Agent:
  - A2A-Agent-Card unter `/.well-known/agent-card.json`
  - zusätzlich `GET /v1/card`
  - A2A-Message-Endpoint `POST /v1/message:send`
- Business-Agent -> Backend-Mocks:
  - MCP Streamable HTTP über `/mcp`

## Implementierungsdetails

### Orchestrator

- Der Orchestrator lädt alle verfügbaren A2A-Agent-Cards aus `app.orchestrator.agent-base-urls`.
- Für jeden Kundenschritt sieht das Modell:
  - verfügbare Agent-Cards und Skills
  - bisherigen Conversation-Verlauf
  - aktuellen Workflow-Status
  - bekannte Fakten
- Das Modell entscheidet strukturiert zwischen:
  - `DELEGATE`
  - `ASK_CLARIFICATION`
- Bei `DELEGATE` ruft der Orchestrator genau einen Business-Agent per A2A auf.
- Bei `ASK_CLARIFICATION` antwortet der Orchestrator selbst mit einer kurzen Rückfrage.

### A2A-Stack

- Der aktuelle A2A-Stack nutzt direkt `io.github.a2asdk`.
- Auf Client-Seite verwendet der Orchestrator:
  - `A2ACardResolver`
  - `RestTransport`
  - `MessageSendParams`
- Auf Server-Seite exponieren Travel und Medical ihre A2A-Endpunkte über Spring MVC Controller und rendern die Standard-A2A-HTTP-Responses selbst.
- Die A2A-Wire-Grenze nutzt die SDK-Standardtypen aus `io.a2a.spec.*` und die standardisierten `/v1/...`-REST-Pfade.

### A2A-Parsing-Workaround

- Ausgehende A2A-HTTP-JSON-Payloads werden standardkonform über `ProtoUtils.ToProto` gerendert.
- Eingehende Standard-Request-Payloads werden im Server aktuell manuell in `MessageSendParams` gemappt.
- Grund ist ein reproduzierbares SDK-Verhalten bei `ProtoUtils.FromProto` für verschachtelte `data`-Payloads und verschachtelte Task-Metadaten.
- Der Nachweis liegt in:
  - [A2aSdkProtoUtilsIssueReproTest.kt](/Users/rst/git/rst-spring-ai-multi-agent/shared-kernel/src/test/kotlin/com/rst/multiagent/shared/A2aSdkProtoUtilsIssueReproTest.kt)
  - [a2a-sdk-proto-utils-issue-draft.md](/Users/rst/git/rst-spring-ai-multi-agent/docs/a2a-sdk-proto-utils-issue-draft.md)
- Die öffentliche Wire-Form bleibt trotzdem Standard-A2A HTTP+JSON.

### Kundenseitige Live-Updates

- Live-Updates für REST-Kunden laufen nicht über A2A, sondern über SSE.
- Dafür nutzt der Orchestrator einen in-memory `ConversationEventBus`, der neue `ConversationSnapshot`s an offene SSE-Emitter verteilt.
- Persistenz und Live-Push sind getrennt:
  - Persistenz liegt in PostgreSQL
  - Live-Delivery läuft über SSE

## Wichtige Unterschiede zum Ursprungsplan

- Der Orchestrator routet nicht mehr per Keyword-Logik, sondern per LLM-Entscheidung.
- Die frühere feste `ConversationRoute`-Enum ist entfernt; statt dessen wird der selektierte Agentenname im Conversation-State gespeichert.
- Zusätzliche Business-Agenten lassen sich über `app.orchestrator.agent-base-urls` anschließen, solange sie eine A2A-Agent-Card liefern.
- Die vier Mock-Backends sind echte MCP-Server; nur deren Such- und Buchungslogik bleibt deterministisch gemockt.
- Der lokale Smoke-Test läuft gegen reale Bedingungen, also mit echtem `OPENAI_API_KEY` und echtem OpenAI-Aufruf im Orchestrator.

## Noch offene Deltas zum Originalplan

- Das Repo verwendet aktuell nicht das ursprünglich genannte Spring-AI-A2A-Integrationsprojekt, sondern den A2A-Java-SDK-Stack direkt.
- Die A2A-Server der Fachagenten sind eigene Spring-MVC-Controller, nicht Spring-AI-A2A-Server-Autokonfiguration.
- Es gibt noch keine dedizierte Golden-Dialog-Test-Suite für Travel und Medical.
- A2A-Advanced-Capabilities sind derzeit deaktiviert:
  - `streaming(false)`
  - `pushNotifications(false)`
  - `stateTransitionHistory(false)`
- `compose.yaml` provisioniert aktuell nur PostgreSQL; der vollständige App-Stack wird über Skripte und lokale Prozesse gestartet.
- `a2a-playground` ist aktuell CLI-only.

## Verifikation

- `mvn -q -Dkotlin.compiler.incremental=false test`
- `bash scripts/smoke-test.sh`

Der Smoke-Test setzt `OPENAI_API_KEY` voraus und validiert:

- alle vier Mock-MCP-Server
- Travel- und Medical-Agent-Cards
- Orchestrator-REST, SSE und MCP-Rand
- einen vollständigen Travel-Booking-Flow
- einen vollständigen Medical-Booking-Flow
