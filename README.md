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

Orchestrator und Fachagenten brauchen einen `OPENAI_API_KEY`: Der Orchestrator wählt mit einem Sprachmodell den Fachagenten, der Fachagent liest damit Stadt und Datum aus der Nachricht. Auswahl und Buchung laufen nach festen Regeln, ohne Modell. Ohne Schlüssel starten die Fachagenten, können aber nicht suchen.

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

Die Vorführung zeigt in Claude Desktop, wie der Orchestrator per A2A an die Fachagenten weitergibt und deren A2UI-Oberfläche als Terminansicht erscheint. Klicks ändern die Ansicht an Ort und Stelle, das Modell erfährt den neuen Stand über den Modellkontext.

Einmalig Claude Desktop einrichten: In `~/Library/Application Support/Claude/claude_desktop_config.json` (Windows: `%APPDATA%\Claude\claude_desktop_config.json`) den Server eintragen und Claude Desktop neu starten. `mcp-remote` setzt den lokalen HTTP-Endpunkt auf den Prozess um, den Claude Desktop startet; ein Tunnel ist nicht nötig.

```json
{
  "mcpServers": {
    "medical-portal": {
      "command": "npx",
      "args": ["-y", "mcp-remote@0.19.0", "http://localhost:8080/mcp"]
    }
  }
}
```

Findet Claude Desktop `npx` nicht, den vollen Pfad eintragen, etwa `/opt/homebrew/bin/npx`. Unter Einstellungen → Entwickler sollte der Server als „running“ erscheinen.

1. Stack starten: `bash scripts/demo-stack.sh start`. Erst danach Claude Desktop starten oder den Server dort neu verbinden.
2. In einem neuen Chat schreiben: „Ich brauche morgen einen Zahnarzttermin in Berlin.“
   Claude ruft `conversation_step` auf, der Orchestrator wählt per LLM den Zahnarzt-Agenten und spricht ihn per A2A an. Unter der Antwort erscheint nach einigen Sekunden die Terminansicht mit einer Karte je Praxis und ihren freien Zeiten.
3. In einer Karte eine Zeit anklicken, etwa 09:10 bei „Praxis Mitte Berlin“.
   Die App schickt den Klick per `conversation_action` am Modell vorbei an den Zahnarzt-Agenten. Dieselbe Ansicht zeigt ohne Modellrunde den vorgemerkten Termin mit „Termin buchen“ und „Andere Praxis“.
   Unter „Andere Zeiten“ stehen die übrigen Zeiten der Praxis; ein Klick darauf wechselt den Termin. „Andere Praxis“ führt zurück zu allen Karten.
4. „Termin buchen“ klicken. Dieselbe Ansicht zeigt Praxis, Zeit, Adresse und Buchungsreferenz.
   Der QR-Code darunter enthält den Termin selbst. Mit der Handykamera gescannt, bietet das Handy ihn für den Kalender an, ohne Verbindung zum Portal. Adresse und Dauer sind erfunden.
5. Schreiben: „Danke. Ich brauche außerdem einen Augenarzttermin in Berlin, auch morgen.“
   Claude kennt die Zahnarztbuchung aus dem Modellkontext, den die App nach jedem Klick meldet. Der Orchestrator wechselt zum Augenarzt-Agenten, eine neue Ansicht zeigt dessen Praxen und Zeiten.
6. Zum Schluss `bash scripts/demo-stack.sh stop`.

Hinweise:
- Claude Desktop zeigt die Ansicht manchmal eingeklappt. Ein Klick darauf klappt sie auf, erst dann wird sie geladen.
- Claude schreibt seine Antwort, bevor der Patient klickt. Ihr Text gibt den Stand vor den Klicks wieder; die Ansicht zeigt den aktuellen.
- Die Antwortvorschläge, die Claude unter seine Antwort setzt, kommen von Claude, nicht vom Portal.
- Statt zu klicken kann der Patient eine Uhrzeit schreiben, etwa „11 Uhr“. Um 14:00 Uhr haben zwei Zahnarztpraxen frei, um 15:00 Uhr zwei Augenarztpraxen: Dann fragt der Agent nach der Praxis.
- „Morgen“ rechnet der Fachagent nach dem Systemdatum um, die Mocks liefern Termine an diesem Tag.

### Mit MCPJam prüfen

MCPJam eignet sich zum Prüfen von Tools, Ansicht und Nachrichten zwischen App und Host (Ansicht „Raw“ und die Logs).

1. Stack starten, dann `npx @mcpjam/inspector@3.33.0`. Es öffnet sich im Browser.
2. Unter „Connect“ den Server `http://localhost:8080/mcp` verbinden. Unter den Tools stehen `conversation_action` und `conversation_view` mit `visibility: ["app"]`.
3. Im „Playground“ den Ablauf ab Schritt 2 durchspielen. Der Chat braucht keinen eigenen API-Key, MCPJam stellt ein Modell bereit.

Grenzen von MCPJam 3.33.0:
- Es bestätigt den Modellkontext der App, gibt ihn aber nicht ans Modell weiter. Nach Klicks kennt das Modell den neuen Stand nicht und fragt beim nächsten Schritt womöglich erneut nach einer Auswahl.
- Es spielt jede Nachricht zugleich in den Ansichten „Claude“, „ChatGPT“ und „Cursor“ ab, jede mit eigener Unterhaltung.

### In ChatGPT prüfen

Noch nicht geprüft. ChatGPT erreicht nur öffentliche HTTPS-Adressen, der lokale Stack braucht dafür einen Tunnel.

1. Stack starten und `http://localhost:8080` über einen HTTPS-Tunnel freigeben.
2. In ChatGPT den Developer Mode einschalten (Plus, Pro, Business, Enterprise oder Education) und eine App mit der Adresse `https://<tunnel-host>/mcp` anlegen.
3. Den Ablauf ab Schritt 2 durchspielen.

Offen ist dabei, ob ChatGPT `_meta` des Tool-Ergebnisses an die App und den Modellkontext ans Modell gibt.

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

`conversation_step` verweist in `_meta` auf die MCP App `ui://medical-portal/appointment` (für ChatGPT zusätzlich als `openai/outputTemplate`). Hat der Client bei `initialize` MCP Apps angekündigt, enthält das Ergebnis die A2UI-Oberfläche des Fachagenten in `_meta["org.a2ui/ui"].messages`, wie es die A2UI-Erweiterung für MCP vorsieht. Hosts geben `_meta` an die App, nicht an das Modell. Eine eingebettete Ressource im `content` gäbe Claude Desktop dem Modell statt der App, auch mit `audience: ["user"]`.

Das Modell bekommt dann nur die erste Zeile der Antwort und einen Verweis auf die Ansicht, damit es die Optionen nicht noch einmal als Liste schreibt; auch der Verlauf in `get_conversation_state` ist für solche Clients so gekürzt. Gespeichert, über REST und für Clients ohne MCP Apps bleibt die volle Antwort erhalten. Ein Klick ruft das Tool `conversation_action` auf, das nur die App sieht (`visibility: ["app"]`). Es leitet den Klick ohne erneutes Routing per A2A an den zugewiesenen Fachagenten, die App zeigt dessen Antwort in derselben Ansicht. Danach meldet sie den Antworttext per `ui/update-model-context` an den Host.

Claude Desktop lädt die App bei jedem Chatwechsel neu und gibt ihr wieder das erste Ergebnis. Das Portal speichert deshalb die letzte Oberfläche je Unterhaltung. Die App holt sie beim Laden mit dem Tool `conversation_view`, das ebenfalls nur sie sieht, und zeigt so die Vormerkung oder die Buchung. Antwortet das Portal nicht innerhalb von zwei Sekunden, zeigt sie das Ergebnis des Hosts. Ein Klick nach der Buchung ändert nichts, die Ansicht zeigt dann die Buchung.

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

Für direkte A2A-Checks eignet sich [scripts/a2a-curl-demo.sh](scripts/a2a-curl-demo.sh). Auch ohne Orchestrator braucht der Fachagent für die Suche einen `OPENAI_API_KEY`:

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
