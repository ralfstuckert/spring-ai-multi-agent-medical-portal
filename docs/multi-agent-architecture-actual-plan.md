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

- Die Fachagenten sprechen A2A 1.0 über HTTP+JSON mit dem A2A-SDK 1.4 (`org.a2aproject.sdk`).
- Auf Server-Seite stellt der A2A-Server von Spring AI Agent den Dialog-Graph bereit (`SpecialistA2aConfiguration`). Ein Dialog ist ein A2A-Task, der bei jeder Rückfrage auf `TASK_STATE_INPUT_REQUIRED` wartet und mit der Buchung abgeschlossen ist. Die Tasks liegen in Postgres (`JdbcTaskStore`, Tabelle `a2a_tasks`).
- Antworten bestehen aus einem Text-Part und einem Daten-Part mit der `AgentReply` (`A2aProtocol` in `shared-kernel`).
- Auf Client-Seite nutzen Orchestrator und Playground `A2aRestClient`, eine dünne Hülle um `A2ACardResolver` und `RestTransport` des SDK. Der Orchestrator merkt sich die ID des wartenden Tasks im `workflowState.context` der Unterhaltung.
- Das SDK 0.3 (`io.github.a2asdk`) und der Workaround für sein `ProtoUtils`-Parsing sind entfernt; der Maven Enforcer verhindert, dass es wieder in den Build gelangt.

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
