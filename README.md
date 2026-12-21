# Spring AI Multi-Agent Demo

Dieses Repository implementiert aktuell ein medizinisches Service-Portal als Maven-Monorepo in Kotlin. Der einzige öffentliche Einstieg ist der `orchestrator-service`, der Patientendialoge über REST, SSE und MCP entgegennimmt und per A2A an zwei Fachagenten delegiert:

- `dentist-agent-service`
- `ophthalmologist-agent-service`

Jeder Fachagent aggregiert zwei provider-spezifische MCP-Server, normalisiert die Suchergebnisse in eine gemeinsame Auswahlliste und bucht anschließend gezielt beim gewählten Provider.

```mermaid
flowchart LR
    Patient["Patient<br/>REST / SSE / MCP"] --> Portal["orchestrator-service<br/>Medical services portal<br/>Spring AI + OpenAI<br/>REST / SSE / MCP<br/>A2A client"]
    ChatGPT["ChatGPT / Developer Mode"] <--> |MCP| Portal

    Portal -->|A2A HTTP+JSON| DentistAgent["dentist-agent-service<br/>A2A server<br/>provider aggregation"]
    Portal -->|A2A HTTP+JSON| OphAgent["ophthalmologist-agent-service<br/>A2A server<br/>provider aggregation"]

    subgraph Dentists["Dentist providers"]
        DentistAgent -->|MCP| DentistA["dentist-provider-a-mcp-mock"]
        DentistAgent -->|MCP| DentistB["dentist-provider-b-mcp-mock"]
    end

    subgraph Ophthalmologists["Ophthalmologist providers"]
        OphAgent -->|MCP| OphA["ophthalmologist-provider-a-mcp-mock"]
        OphAgent -->|MCP| OphB["ophthalmologist-provider-b-mcp-mock"]
    end

    Playground["A2A Playground<br/>CLI / Web Dev Tool"] --> DentistAgent
    Playground --> OphAgent

    Portal --> PgOrch[("Postgres schema orchestrator")]
    DentistAgent --> PgDent[("Postgres schema dentist")]
    OphAgent --> PgOph[("Postgres schema ophthalmologist")]
```

Die aktuelle Zielarchitektur ist in [docs/medical-services-portal-architecture-plan.md](docs/medical-services-portal-architecture-plan.md) beschrieben. Die Mermaid-Quelle liegt in [docs/medical-portal-architecture.mmd](docs/medical-portal-architecture.mmd). Die älteren Architekturpläne bleiben bewusst als historische Referenz erhalten.

## Überblick

- Der Orchestrator exponiert REST, SSE und MCP und beschreibt sich am MCP-Rand generisch als medizinisches Service-Portal.
- Routing und Delegation erfolgen über A2A-Agent-Cards der verfügbaren Fachagenten.
- Der Dentist-Agent arbeitet gegen zwei Zahnarzt-Provider-MCP-Server.
- Der Ophthalmologist-Agent arbeitet gegen zwei Augenarzt-Provider-MCP-Server.
- Provider-Metadaten wie `providerId` und `providerName` bleiben von der Suche bis zur Buchungsbestätigung erhalten.
- Orchestrator, Dentist-Agent und Ophthalmologist-Agent persistieren ihren Zustand jeweils in einem eigenen Postgres-Schema.
- Die Fachagenten führen ihren Dialog als Graph mit [Spring AI Agent](https://github.com/spring-projects-experimental/spring-ai-agent) (experimentell, Version 0.8.1). Jede Antwort unterbricht den Graph, die nächste Nachricht setzt ihn fort. Der Zwischenstand liegt in der Tabelle `agent_checkpoints`, sodass ein Dialog einen Neustart übersteht. Die Knoten und Übergänge beschreibt der Kommentar an `SpecialistAgentService`.
- Die Fachagenten sprechen A2A 1.0 über HTTP+JSON, bereitgestellt vom A2A-Server von Spring AI Agent (A2A-SDK 1.4). Ein Dialog ist ein A2A-Task: Jede Rückfrage lässt den Task auf `TASK_STATE_INPUT_REQUIRED` warten, mit der Antwort als Text-Part und den strukturierten Daten (Phase, Termine, Buchung) als Daten-Part. Die Tasks liegen in der Tabelle `a2a_tasks`.
- Mit der Buchung ist der Task abgeschlossen (`TASK_STATE_COMPLETED`, die Buchung als Artefakt). Die nächste Nachricht beginnt einen neuen Dialog, ein Nachbuchen aus der alten Terminliste gibt es nicht mehr.
- Der Orchestrator merkt sich die ID des wartenden Tasks in seiner Unterhaltung (`workflowState.context`) und setzt ihn mit der nächsten Nachricht fort.
- Unterhaltungen, die vor der Umstellung auf A2A 1.0 begonnen wurden, starten danach von vorn. Die alte Tabelle `sessions` wird mit der Migration V4 gelöscht, samt ihrer Daten.
- Kündigt ein MCP-Client MCP Apps an (zum Beispiel ChatGPT oder MCPJam), zeigt er Terminliste, Auswahl und Buchung als Oberfläche mit Schaltflächen. Die Fachagenten beschreiben sie in [A2UI](https://a2ui.org) 1.0, der Orchestrator liefert dazu eine MCP App als Renderer aus. Ein Klick wirkt wie die entsprechende Texteingabe. Clients ohne MCP Apps und REST bleiben bei Text. Die Bewertung steht in [docs/a2ui-evaluation.md](docs/a2ui-evaluation.md).
- Tests verwenden H2 im PostgreSQL-Kompatibilitätsmodus und fahren dieselben Flyway-Migrationen.
- Java und das Kotlin-JVM-Target stehen auf 25.

## Module

- `shared-kernel`: gemeinsame DTOs, Workflow-Modelle, A2A-Protokoll und -Client (`A2aProtocol`, `A2aRestClient`) und MCP-Schemata
- `orchestrator-service`: REST/SSE/MCP-Einstieg, LLM-gestütztes Routing und Delegation an Fachagenten
- `a2ui-mcp-app`: MCP App, die die A2UI-Oberflächen der Fachagenten im Host rendert; mit Vite zu einer HTML-Datei gebaut, die der Orchestrator unter `ui://medical-portal/appointment` ausliefert
- `specialist-agent-core`: gemeinsame Logik der Fachagenten; das Fachgebiet und die Provider kommen aus `app.specialist` in der `application.yml` des jeweiligen Dienstes
- `dentist-agent-service`: A2A-Fachagent für Zahnarzttermine
- `ophthalmologist-agent-service`: A2A-Fachagent für Augenarzttermine
- `provider-mcp-mock`: deterministischer Provider-Mock, der je Profil einen anderen Provider darstellt (`dentist-a`, `dentist-b`, `ophthalmologist-a`, `ophthalmologist-b`)
- `a2a-playground`: kleine CLI/Web-Hilfe für direkte A2A-Dialogtests ohne Orchestrator

## Ports

- `orchestrator-service`: `8080`
- `dentist-agent-service`: `8081`
- `ophthalmologist-agent-service`: `8082`
- `dentist-provider-a-mcp-mock` (Profil `dentist-a`): `8093`
- `dentist-provider-b-mcp-mock` (Profil `dentist-b`): `8094`
- `ophthalmologist-provider-a-mcp-mock` (Profil `ophthalmologist-a`): `8095`
- `ophthalmologist-provider-b-mcp-mock` (Profil `ophthalmologist-b`): `8096`

## Build und Tests

Kompletter Build:

```bash
mvn clean test
```

Das Modul `a2ui-mcp-app` lädt beim ersten Build Node und npm in `a2ui-mcp-app/node` und installiert die Pakete nach `package-lock.json`. Ein lokal installiertes Node wird dafür nicht gebraucht.

Gezielte Tests:

```bash
mvn -pl orchestrator-service -am -Dtest=ConversationControllerIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test
mvn -pl dentist-agent-service -am -Dtest=DentistAgentContractTest -Dsurefire.failIfNoSpecifiedTests=false test
mvn -pl ophthalmologist-agent-service -am -Dtest=OphthalmologistAgentContractTest -Dsurefire.failIfNoSpecifiedTests=false test
mvn -pl specialist-agent-core -am -Dtest=SpecialistAgentServiceTest -Dsurefire.failIfNoSpecifiedTests=false test
mvn -pl provider-mcp-mock -am -Dtest=ProviderMcpMockIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false test
```

## Lokale Voraussetzungen

Für lokale End-to-End-Läufe wird Postgres über [compose.yaml](compose.yaml) gestartet:

```bash
docker compose up -d postgres
```

Standardwerte:

- Datenbank: `multiagent`
- Benutzer: `multiagent`
- Passwort: `multiagent`
- Host: `localhost:5432`

Die persistierenden Services verwenden standardmäßig:

- `ORCHESTRATOR_DB_URL`
- `DENTIST_DB_URL`
- `OPHTHALMOLOGIST_DB_URL`
- die jeweiligen `*_DB_USERNAME`- und `*_DB_PASSWORD`-Varianten

Für echte Orchestrator-Routing-Entscheidungen wird zusätzlich ein `OPENAI_API_KEY` benötigt.

## Lokaler Start

Ein Befehl startet Postgres, die vier Provider-Mocks, beide Fachagenten und den Orchestrator aus den JARs und wartet, bis alle bereit sind:

```bash
export OPENAI_API_KEY=<dein-key>
bash scripts/demo-stack.sh start
```

- `start --skip-build` überspringt den Maven-Build.
- `status` zeigt je Dienst, ob er läuft und bereit ist, und wo sein Log liegt.
- `stop` beendet genau die Prozesse, die `start` begonnen hat, und Postgres nur, wenn `start` ihn gestartet hat. Die Daten bleiben erhalten.

Prozess-IDs und Logs liegen in `.demo/`. Belegte Ports oder ein fehlender API-Key lassen `start` abbrechen, bevor etwas startet.

Ohne das Skript läuft jeder Dienst in einem eigenen Terminal. `mvn install` stellt vorher die gemeinsamen Module bereit.

```bash
docker compose up -d postgres
mvn install -DskipTests
export OPENAI_API_KEY=<dein-key>
mvn -pl provider-mcp-mock spring-boot:run -Dspring-boot.run.profiles=dentist-a
mvn -pl provider-mcp-mock spring-boot:run -Dspring-boot.run.profiles=dentist-b
mvn -pl provider-mcp-mock spring-boot:run -Dspring-boot.run.profiles=ophthalmologist-a
mvn -pl provider-mcp-mock spring-boot:run -Dspring-boot.run.profiles=ophthalmologist-b
mvn -pl dentist-agent-service spring-boot:run
mvn -pl ophthalmologist-agent-service spring-boot:run
mvn -pl orchestrator-service spring-boot:run
```

Der Orchestrator entdeckt die Fachagenten über `app.orchestrator.agent-base-urls`. Der MCP-Rand akzeptiert standardmäßig ChatGPT/OpenAI-Origins sowie lokale Origins.

## Demo vorführen

Die Vorführung zeigt in einem MCP-Host, wie der Orchestrator per A2A an die Fachagenten weitergibt und deren A2UI-Oberfläche als Terminansicht erscheint.

1. Stack starten: `bash scripts/demo-stack.sh start`.
2. MCPJam starten: `npx @mcpjam/inspector@3.33.0`. Es öffnet sich im Browser.
3. Unter „Connect“ den Server `http://localhost:8080/mcp` hinzufügen und verbinden. Unter den Tools stehen `conversation_step`, `get_conversation_state` und `cancel_conversation`.
4. Im „Playground“ schreiben: „Ich brauche morgen einen Zahnarzttermin in Berlin.“
   Das Modell ruft `conversation_step` auf, der Orchestrator wählt per LLM den Zahnarzt-Agenten und spricht ihn per A2A an. Unter dem Aufruf erscheint die Terminansicht mit vier Optionen. Der Chat braucht keinen eigenen API-Key, MCPJam stellt ein Modell bereit.
5. Bei einer Option „Wählen“ klicken.
   In der Ansicht steht „Gesendet: Ich wähle Option 2.“, im Chat erscheint dieselbe Nachricht des Patienten. Das Modell ruft `conversation_step` auf, eine neue Ansicht zeigt die gewählte Option mit „Buchen“ und „Andere Option“. Jeder Klick kostet eine Modellrunde, etwa 10 bis 15 Sekunden.
6. „Buchen“ klicken. Die nächste Ansicht zeigt die Buchungsreferenz, das Modell bestätigt die Buchung.
7. Schreiben: „Danke. Ich brauche außerdem einen Augenarzttermin in Berlin, auch morgen.“
   Der Orchestrator wechselt zum Augenarzt-Agenten. Das Modell kennt die Zahnarztbuchung, weil jeder Klick als Nachricht in seinem Verlauf steht.
8. Zum Schluss `bash scripts/demo-stack.sh stop`.

Hinweise:
- MCPJam spielt jede Nachricht zugleich in den Ansichten „Claude“, „ChatGPT“ und „Cursor“ ab, jede mit eigener Unterhaltung.
- Ältere Ansichten im Chat bleiben sichtbar, nehmen nach ihrem Klick aber keinen weiteren an.
- „Morgen“ rechnet der Fachagent nach dem Systemdatum um, die Mocks liefern Termine an diesem Tag. Das Modell des Hosts kennt das Datum oft nicht und weist darauf hin, dass es es nicht prüfen kann.

### In ChatGPT prüfen

Noch nicht geprüft. ChatGPT erreicht nur öffentliche HTTPS-Adressen, der lokale Stack braucht dafür einen Tunnel.

1. Stack starten und `http://localhost:8080` über einen HTTPS-Tunnel freigeben.
2. In ChatGPT den Developer Mode einschalten (Plus, Pro, Business, Enterprise oder Education) und eine App mit der Adresse `https://<tunnel-host>/mcp` anlegen.
3. Den Ablauf ab Schritt 4 durchspielen.

Offen ist dabei, ob ChatGPT die Nachrichten der App (`ui/message`) annimmt. Tut es das nicht, zeigt die Ansicht nach einem Klick den Text zum Abtippen.

## Smoke-Test

```bash
bash scripts/smoke-test.sh
```

Der Smoke-Test startet bei Bedarf Postgres, fährt alle aktiven Services hoch, prüft die Agent-Cards und MCP-Tools und läuft zwei End-to-End-Flows durch den Orchestrator:

- Zahnarzt
- Augenarzt

Dafür muss `OPENAI_API_KEY` gesetzt sein.

## Orchestrator lokal testen

REST-Conversation anlegen:

```bash
curl -sS -X POST http://localhost:8080/api/conversations
```

Zahnarzt-Flow starten:

```bash
curl -sS -X POST http://localhost:8080/api/conversations/<conversation-id>/messages \
  -H 'Content-Type: application/json' \
  -d '{"userMessage":"Ich brauche morgen einen Zahnarzttermin in Berlin"}'
```

Augenarzt-Flow starten:

```bash
curl -sS -X POST http://localhost:8080/api/conversations/<conversation-id>/messages \
  -H 'Content-Type: application/json' \
  -d '{"userMessage":"Ich brauche morgen einen Augenarzttermin in Berlin"}'
```

SSE-Stream öffnen:

```bash
curl -N http://localhost:8080/api/conversations/<conversation-id>/events
```

## Orchestrator über MCP ansprechen

Der MCP-Endpunkt des Portals liegt unter `http://localhost:8080/mcp`. Für lokale Tests ist [scripts/mcp-curl-demo.sh](scripts/mcp-curl-demo.sh) der einfachste Einstieg.

Der Orchestrator-MCP-Server kann außerdem direkt in MCP-Clients eingebunden werden, zum Beispiel lokal mit `mcpjam` gegen `http://localhost:8080/mcp`.
Für ChatGPT siehe [In ChatGPT prüfen](#in-chatgpt-prüfen).

Verfügbare Portal-Tools:

- `conversation_step`
- `get_conversation_state`
- `cancel_conversation`

### Terminansicht als MCP App

`conversation_step` verweist in `_meta` auf die MCP App `ui://medical-portal/appointment` (für ChatGPT zusätzlich als `openai/outputTemplate`). Hat der Client bei `initialize` MCP Apps angekündigt, enthält das Ergebnis die A2UI-Oberfläche des Fachagenten als eingebettete Ressource (`application/a2ui+json`). Die App zeigt sie an. Ein Klick schickt dem Host eine Nachricht im Namen des Patienten, etwa „Ich wähle Option 2.“; den Text legt der Fachagent an der Schaltfläche fest. Das Modell des Hosts führt den Dialog damit über `conversation_step` fort. Die Ressource ist mit `audience: ["user"]` als nur für den Nutzer bestimmt gekennzeichnet.

Prüfen mit MCPJam:

```bash
npx @mcpjam/inspector@3.33.0
```

1. Server `http://localhost:8080/mcp` verbinden.
2. Den Ablauf aus „Demo vorführen“ im Playground-Chat durchspielen.

Beispiele:

```bash
bash scripts/mcp-curl-demo.sh list-tools

bash scripts/mcp-curl-demo.sh step \
  --message "Ich brauche morgen einen Zahnarzttermin in Berlin"

bash scripts/mcp-curl-demo.sh state \
  --conversation-id <conversation-id>

bash scripts/mcp-curl-demo.sh cancel \
  --conversation-id <conversation-id>

bash scripts/mcp-curl-demo.sh preflight
```

Für manuelle JSON-RPC-Tests gilt weiterhin der Ablauf:

1. `initialize`
2. `notifications/initialized`
3. `tools/list` oder `tools/call`

## Provider-MCP-Server direkt ansprechen

Die Provider-Mocks exponieren Streamable HTTP MCP unter `/mcp`:

- Dentist Provider A: `http://localhost:8093/mcp`
- Dentist Provider B: `http://localhost:8094/mcp`
- Ophthalmologist Provider A: `http://localhost:8095/mcp`
- Ophthalmologist Provider B: `http://localhost:8096/mcp`

Tool-Verträge:

- Zahnarzt: `search_dentist_appointments`, `book_dentist_appointment`
- Augenarzt: `search_ophthalmologist_appointments`, `book_ophthalmologist_appointment`

Beispiele:

```bash
bash scripts/mcp-curl-demo.sh --origin http://localhost --url http://localhost:8093/mcp list-tools

bash scripts/mcp-curl-demo.sh \
  --origin http://localhost \
  --url http://localhost:8093/mcp \
  call-tool \
  --tool search_dentist_appointments \
  --arguments-json '{"city":"Berlin","appointmentDate":"2026-03-26"}'

bash scripts/mcp-curl-demo.sh \
  --origin http://localhost \
  --url http://localhost:8095/mcp \
  call-tool \
  --tool search_ophthalmologist_appointments \
  --arguments-json '{"city":"Berlin","appointmentDate":"2026-03-26"}'
```

## Fachagenten direkt ansprechen

Beide Fachagenten liefern eine Agent-Card nach A2A 1.0 unter `/.well-known/agent-card.json` und sprechen HTTP+JSON: `POST /message:send` sendet eine Nachricht, `GET /tasks/{taskId}` liest einen Task. Das Präfix `/v1` von A2A 0.3 gibt es nicht mehr.

Eine Nachricht ohne `taskId` beginnt einen neuen Task. Wartet er auf eine Antwort, geht die nächste Nachricht mit seiner ID an den Agenten:

Für direkte A2A-Checks eignet sich [scripts/a2a-curl-demo.sh](scripts/a2a-curl-demo.sh):

```bash
bash scripts/a2a-curl-demo.sh dentist-card
bash scripts/a2a-curl-demo.sh ophthalmologist-card

bash scripts/a2a-curl-demo.sh dentist \
  --message "Morgen Zahnarzt in Berlin"

bash scripts/a2a-curl-demo.sh dentist \
  --conversation-id <contextId> --task-id <taskId> \
  --message "1"

bash scripts/a2a-curl-demo.sh ophthalmologist \
  --message "Morgen Augenarzt in Berlin"

bash scripts/a2a-curl-demo.sh send \
  --url http://localhost:8081 \
  --message "Morgen Zahnarzt in Hamburg"
```

## A2A Playground

Für interaktive Direktaufrufe ohne manuelles Payload-Bauen. Ohne `--message` führt der Playground einen Dialog bis zur Buchung und zeigt zu jeder Antwort Task-ID und Status:

```bash
mvn -pl a2a-playground spring-boot:run \
  -Dspring-boot.run.arguments="--agent-url=http://localhost:8081 --message=Morgen Zahnarzt in Berlin"

mvn -pl a2a-playground spring-boot:run \
  -Dspring-boot.run.arguments="--agent-url=http://localhost:8082 --message=Morgen Augenarzt in Berlin"
```

## Demo-Skript für alles zusammen

[scripts/demo-all.sh](scripts/demo-all.sh) bündelt die typischen manuellen Checks gegen Orchestrator, Fachagenten und Provider-MCP-Server.

```bash
bash scripts/demo-all.sh

bash scripts/demo-all.sh --skip-backends

bash scripts/demo-all.sh \
  --mcp-message "Morgen Zahnarzt in Berlin" \
  --dentist-message "Morgen Zahnarzt in Hamburg" \
  --ophthalmologist-message "Morgen Augenarzt in München"
```

Das Skript prüft:

- den Root-Endpoint des Orchestrators
- den MCP-Preflight
- `tools/list` und `conversation_step` des Orchestrators
- beide Fachagenten direkt über A2A
- alle vier Provider-MCP-Server direkt
