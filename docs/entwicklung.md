# Entwicklung

Dieses Dokument hilft beim Arbeiten am Code: Aufbau, Start, Tests und die Schnittstellen zum direkten Ausprobieren. Das Zusammenspiel der Teile erklärt [A2A und A2UI](a2a-und-a2ui.md), die Vorführung im Chat beschreibt [Die Demo vorführen](vorfuehrung.md).

## Module

| Modul | Aufgabe |
|---|---|
| `shared-kernel` | Gemeinsame Datentypen, A2A-Protokoll und A2A-Client |
| `agent-registry-service` | Verzeichnis der laufenden Fachagenten, im Arbeitsspeicher |
| `orchestrator-service` | Eingang über REST, SSE und MCP, Auswahl des Fachagenten |
| `a2ui-mcp-app` | HTML-Seite, die A2UI im Host zeichnet; Vite baut sie zu einer einzigen Datei, die der Orchestrator ausliefert |
| `specialist-agent-core` | Gemeinsame Logik der Fachagenten: Anmeldung bei der Registry, Dialog, Suche, Buchung, Oberfläche |
| `dentist-agent-service` | Fachagent für Zahnarzttermine, fast nur Konfiguration |
| `ophthalmologist-agent-service` | Fachagent für Augenarzttermine, fast nur Konfiguration |
| `provider-mcp-mock` | Attrappe eines Anbieters mit festen Terminen; das Spring-Profil bestimmt, welcher Anbieter es ist |
| `a2a-playground` | Kleines Kommandozeilenprogramm für Dialoge direkt mit einem Fachagenten |

Orchestrator und Fachagenten speichern ihren Zustand in Postgres, jeder Dienst in einem eigenen Schema.

## Voraussetzungen

- Java 25, Maven, Docker, Python 3 und `curl`
- Ein API-Key für das [Sprachmodell](#sprachmodell-wählen) in der Umgebung, ohne weitere Angabe `OPENAI_API_KEY`

Node muss nicht installiert sein. Der erste Build lädt es nach `a2ui-mcp-app/node`.

## Sprachmodell wählen

Die Umgebungsvariable `MEDICAL_LLM` wählt beim Start den Anbieter für den Orchestrator und beide Fachagenten. Gebraucht wird nur der API-Key des gewählten Anbieters.

| `MEDICAL_LLM` | Modell | API-Key |
|---|---|---|
| `openai` oder ohne Angabe | `gpt-5-mini` | `OPENAI_API_KEY` |
| `anthropic` | `claude-haiku-5-5` | `ANTHROPIC_API_KEY` |

Der Key für Claude kommt aus der [Claude Console](https://platform.claude.com/), ein Claude-Abo genügt nicht.

```bash
export ANTHROPIC_API_KEY=<dein-key>
```

```bash
MEDICAL_LLM=anthropic bash scripts/demo-stack.sh start
```

Zum Wechseln den Stack stoppen und neu starten, `--skip-build` genügt. Ein anderes Modell von Claude setzt `SPRING_AI_ANTHROPIC_CHAT_MODEL`. Startet man einen Dienst einzeln, braucht er dieselben Variablen.

## Starten und stoppen

```bash
bash scripts/demo-stack.sh start
```

Das Skript baut die JARs, startet Postgres und alle acht Dienste und wartet, bis sie bereit und die Fachagenten bei der Registry angemeldet sind. `start --skip-build` überspringt den Build.

```bash
bash scripts/demo-stack.sh status
```

```bash
bash scripts/demo-stack.sh stop
```

Logs und Prozess-IDs liegen in `.demo/`.

| Dienst | Port |
|---|---|
| `orchestrator` | 9080 |
| `dentist-agent` | 9081 |
| `ophthalmologist-agent` | 9082 |
| `registry` | 9083, nur auf dem eigenen Rechner erreichbar |
| `dentist-provider-a`, `dentist-provider-b` | 9093, 9094 |
| `ophthalmologist-provider-a`, `ophthalmologist-provider-b` | 9095, 9096 |
| `postgres` | 5432 |

### Einen einzelnen Dienst neu starten

Nach einer Änderung an einem Fachagenten muss nicht der ganze Stack neu starten. Am Beispiel des Zahnarzt-Agenten:

```bash
bash scripts/demo-stack.sh stop dentist-agent
```

```bash
mvn -q -pl dentist-agent-service -am -DskipTests package
```

```bash
bash scripts/demo-stack.sh start dentist-agent
```

Die Namen der Dienste zeigt `status`. Der Dienst braucht dieselbe Wahl des Sprachmodells wie der übrige Stack.

Statt des letzten Befehls startet man `DentistAgentApplication` in der IDE, dann auch mit Debugger. Auch so meldet sich der Agent bei der Registry an. Einen so gestarteten Dienst beendet `stop` nicht, das muss man selbst tun.

## Tests

Vorher den Stack stoppen: `clean` löscht die JARs, aus denen er läuft.

```bash
mvn clean verify
```

Die Tests brauchen weder Docker noch einen API-Key. Statt Postgres nutzen sie die eingebettete Datenbank H2, statt des Sprachmodells feste Antworten.

Eine einzelne Testklasse:

```bash
mvn -pl specialist-agent-core -am -Dtest=SpecialistAgentServiceTest -Dsurefire.failIfNoSpecifiedTests=false test
```

| Testklasse | Prüft |
|---|---|
| `SpecialistAgentServiceTest` | Den Dialog der Fachagenten |
| `AppointmentSelectionTest`, `AppointmentAgreementTest` | Auswahl eines Termins, Zusagen und Absagen |
| `LlmSearchRequestReaderTest` | Stadt und Datum aus der Antwort des Sprachmodells |
| `LlmConversationAgentRouterTest` | Auswahl des Fachagenten aus der Antwort des Sprachmodells |
| `LanguageModelTest` | Wahl des Anbieters je Dienst; beim Zahnarzt auch Antworten eines Ersatzservers für Claude |
| `AgentCardJsonTest`, `AgentRegistrarTest` | Agent-Card als JSON, Anmeldung eines Fachagenten bei der Registry |
| `DentistAgentContractTest`, `OphthalmologistAgentContractTest` | A2A-Schnittstelle der Fachagenten |
| `CatalogAgentRegistryTest`, `NoAgentsTest` | Fachagenten aus dem Verzeichnis, Antwort ohne Fachagenten |
| `ConversationControllerIntegrationTest` | REST, SSE und MCP des Orchestrators |
| `AgentRegistrationsTest`, `AgentRegistryHttpTest` | Anmeldungen der Registry und ihre Schnittstelle |
| `ProviderMcpMockIntegrationTest` | Die vier Anbieter |

### Smoke-Test

Der Smoke-Test startet alle Dienste und bucht je einen Termin beim Zahnarzt und beim Augenarzt, mit dem echten Sprachmodell. Außerdem prüft er ein unklares Anliegen und dass der Augenarzt-Agent während einer Unterhaltung dazukommen kann. Er braucht dieselben Ports wie der Stack, dieser muss also gestoppt sein.

```bash
bash scripts/smoke-test.sh
```

Mit Claude statt OpenAI:

```bash
MEDICAL_LLM=anthropic bash scripts/smoke-test.sh
```

## Schnittstellen ausprobieren

Alle folgenden Befehle brauchen den laufenden Stack. Werte in spitzen Klammern stammen aus einer vorherigen Antwort.

### Alles auf einmal

```bash
bash scripts/demo-all.sh
```

Das Skript spricht nacheinander den Orchestrator, beide Fachagenten und alle vier Anbieter an.

### REST

Eine Unterhaltung anlegen, dann mit ihrer `conversationId` Nachrichten schicken:

```bash
curl -sS -X POST http://localhost:9080/api/conversations
```

```bash
curl -sS -X POST http://localhost:9080/api/conversations/<conversationId>/messages \
  -H 'Content-Type: application/json' \
  -d '{"userMessage":"Ich brauche morgen einen Zahnarzttermin in Berlin"}'
```

Über REST kommt die Antwort immer als Text mit allen Terminen, ohne A2UI.

Mit **SSE** (Server-Sent Events) schickt der Server Ereignisse über eine offene Verbindung. So lässt sich eine Unterhaltung in einem zweiten Terminal mitlesen, bis man mit Strg+C abbricht:

```bash
curl -N http://localhost:9080/api/conversations/<conversationId>/events
```

### MCP am Orchestrator

```bash
bash scripts/mcp-curl-demo.sh list-tools
```

```bash
bash scripts/mcp-curl-demo.sh step --message "Ich brauche morgen einen Zahnarzttermin in Berlin"
```

```bash
bash scripts/mcp-curl-demo.sh state --conversation-id <conversationId>
```

```bash
bash scripts/mcp-curl-demo.sh cancel --conversation-id <conversationId>
```

| Tool | Für wen | Aufgabe |
|---|---|---|
| `conversation_step` | Modell | Nachricht des Patienten weitergeben |
| `get_conversation_state` | Modell | Stand der Unterhaltung lesen |
| `cancel_conversation` | Modell | Unterhaltung abbrechen |
| `conversation_action` | nur App | Klick weitergeben |
| `conversation_view` | nur App | Letzte Oberfläche holen |

Das Skript kündigt keine MCP Apps an und bekommt deshalb Text statt einer Oberfläche.

Aus dem Browser nimmt der Orchestrator nur Anfragen von erlaubten Adressen an (`app.orchestrator.mcp-allowed-origin-patterns`). Ob das klappt, zeigt:

```bash
bash scripts/mcp-curl-demo.sh preflight
```

### A2A an den Fachagenten

```bash
bash scripts/a2a-curl-demo.sh dentist-card
```

```bash
bash scripts/a2a-curl-demo.sh dentist --message "Morgen Zahnarzt in Berlin"
```

Wie man den Dialog bis zur Buchung fortsetzt, steht unter [Ein Dialog ist ein Task](a2a-und-a2ui.md#ein-dialog-ist-ein-task). Für den Augenarzt heißen die Befehle `ophthalmologist-card` und `ophthalmologist`.

Bequemer für längere Dialoge ist der Playground. Er merkt sich den Task und fragt nach der nächsten Eingabe:

```bash
java -jar a2a-playground/target/a2a-playground-0.1.0-SNAPSHOT.jar --agent-url=http://localhost:9081
```

### Registry

Das Verzeichnis der angemeldeten Fachagenten zeigen:

```bash
curl -sS http://localhost:9083/.well-known/ai-catalog.json
```

| Endpunkt | Zweck |
|---|---|
| `GET /.well-known/ai-catalog.json` | Verzeichnis im offenen Format [AI Catalog](https://ai-catalog.io/) 0.9 |
| `POST /v1/agents` | Anmelden mit `id`, `ttlSeconds` (10 bis 3600) und `agentCard`; die Antwort enthält ein `leaseToken` |
| `POST /v1/agents/{id}/heartbeat` | Anmeldung verlängern |
| `DELETE /v1/agents/{id}` | Abmelden |

Verlängern und Abmelden brauchen das Token im Header `X-Registry-Lease-Token`. Für das Anmelden gibt es keinen Standard, die Endpunkte folgen einem Teil der API von [a2a-registry-server](https://github.com/a2a-lib/a2a-registry-server).

Jeder Fachagent meldet sich beim Start mit seiner Agent-Card an und schickt alle 5 Sekunden ein Lebenszeichen. Bleibt es 15 Sekunden aus, fällt er aus dem Verzeichnis. Beim regulären Beenden meldet er sich ab. Ist die Registry nicht erreichbar, läuft er trotzdem und versucht es weiter.

Der Orchestrator liest das Verzeichnis bei jeder Nachricht (`app.orchestrator.registry-url`). Ein neuer Fachagent ist deshalb sofort nutzbar. Fällt die Registry aus, arbeitet er mit den zuletzt bekannten Agenten weiter.

Das alles steckt in `specialist-agent-core`. Ein neuer Fachagent, der es nutzt, braucht dafür nur `app.specialist.registry-url` in seiner Konfiguration.

### MCP an den Anbietern

```bash
bash scripts/mcp-curl-demo.sh --url http://localhost:9093/mcp list-tools
```

```bash
bash scripts/mcp-curl-demo.sh --url http://localhost:9093/mcp call-tool \
  --tool search_dentist_appointments \
  --arguments-json '{"city":"Berlin","appointmentDate":"2027-01-15"}'
```

Beim Augenarzt heißen die Tools `search_ophthalmologist_appointments` und `book_ophthalmologist_appointment`. Die Anbieter liefern für jede Stadt und jedes Datum dieselben Uhrzeiten.

## Datenbank

Datenbank, Benutzer und Passwort heißen lokal alle `multiagent`. Die Schemas `orchestrator`, `dentist` und `ophthalmologist` legt Flyway beim Start an. Flyway ist das Werkzeug, das die SQL-Dateien unter `db/migration` der Reihe nach ausführt.

```bash
docker exec multiagent-postgres psql -U multiagent -d multiagent -c '\dt *.*' -P pager=off
```

Eine andere Datenbank stellt man über Umgebungsvariablen ein, zum Beispiel `ORCHESTRATOR_DB_URL`, `ORCHESTRATOR_DB_USERNAME` und `ORCHESTRATOR_DB_PASSWORD`. Für die Fachagenten beginnen sie mit `DENTIST_` und `OPHTHALMOLOGIST_`.

## Diagramme

Die Diagramme der Doku sind mit [D2](https://d2lang.com) gezeichnet. Die Quellen liegen in `docs/diagramme`, die fertigen Bilder in `docs/images`. Nach einer Änderung das Bild neu erzeugen, zum Beispiel:

```bash
d2 docs/diagramme/frage.d2 docs/images/ablauf-frage.svg
```

## Arbeitsweise

Größere Änderungen werden mit [OpenSpec](https://github.com/Fission-AI/OpenSpec) geplant: erst ein Vorschlag, dann die Umsetzung, danach das Archiv. Was das System leisten soll, steht in [openspec/specs](../openspec/specs), abgeschlossene Änderungen mit ihren Begründungen in [openspec/changes/archive](../openspec/changes/archive).
