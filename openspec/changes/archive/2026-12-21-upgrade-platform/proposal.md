# Proposal

## Why

Das Portal läuft auf einem Vorab-Release (Spring AI 2.0.0-M2) und Spring Boot 4.0.1. Spring AI Agent mit A2A-Unterstützung, das wir in einer späteren Phase nutzen wollen, setzt Spring AI 2.1 und damit Spring Boot 4.2 voraus.

## What Changes

- Spring Boot wird von 4.0.1 auf 4.2.1 angehoben, Spring AI von 2.0.0-M2 auf 2.1.1.
- Kotlin kompiliert für Java 25 statt 24, passend zur bereits verwendeten Java-Version.
- Der OpenAI-Starter und seine Konfigurationsschlüssel heißen `openai` statt `openai-sdk`. Die Umgebungsvariable `OPENAI_API_KEY` bleibt gleich.
- MCP-Fehlerantworten werden an das neue MCP-SDK angepasst und erstmals durch einen Test abgesichert.
- Ein bereits vorhandener Fehler wird behoben: Als JAR gestartet, scheiterte jede Terminsuche mit HTTP 500. Der Smoke-Test hat ihn aufgedeckt, auch auf den alten Versionen.
- Das heutige Verhalten wird als Spec festgehalten. Bis auf die Fehlerbehebung ändert es sich nicht.

Nicht enthalten:

- A2A bleibt auf SDK 0.3.3 und Protokoll 0.3.
- Module werden nicht zusammengelegt.
- Bekannte fachliche Schwächen werden nicht behoben, zum Beispiel die ungenaue Erkennung von Stadt und Bestätigung.

## Capabilities

### New Capabilities

Diese Specs beschreiben bestehendes Verhalten, das bisher nicht dokumentiert ist:

- `appointment-booking`: Termin suchen, auswählen, bestätigen und buchen
- `conversation-api`: Unterhaltung über REST führen und per SSE verfolgen
- `mcp-access`: Portal über MCP nutzen

### Modified Capabilities

Keine.

## Impact

- **Build:** `pom.xml`, `orchestrator-service/pom.xml`
- **Konfiguration:** `orchestrator-service/src/main/resources/application.yml`
- **Code:** eine Zeile je Datei in `ConversationToolService.kt` und den vier Provider-Mocks; parallele Anbieterabfrage in `MedicalAgentService.kt` beider Fachagenten
- **Tests:** ein neuer Testfall im Orchestrator
- **Doku:** README-Angabe zum Kotlin-Ziel
- **Schnittstellen und Datenbankschema:** unverändert
