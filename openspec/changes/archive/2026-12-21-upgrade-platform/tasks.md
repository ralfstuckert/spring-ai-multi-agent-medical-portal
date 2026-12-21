# Tasks

## 1. Ausgangszustand absichern

- [x] 1.1 Test für die MCP-Fehlerantwort bei unbekannter Unterhaltung in `ConversationControllerIntegrationTest` ergänzen; der Test ist auf den alten Versionen grün
- [x] 1.2 Alle Tests auf den alten Versionen ausführen; alle 17 sind grün

## 2. Versionen anheben

- [x] 2.1 Spring Boot 4.2.1, Spring AI 2.1.1 und Kotlin-Ziel 25 in `pom.xml` setzen und die Angabe im README anpassen; `mvn validate` läuft durch
- [x] 2.2 OpenAI-Starter und Konfigurationsschlüssel im Orchestrator auf `openai` umstellen; `openai-sdk` kommt in Build- und Konfigurationsdateien nicht mehr vor
- [x] 2.3 MCP-Fehlerantwort in `ConversationToolService.kt` und den vier Provider-Mocks anpassen; alle Module kompilieren

## 3. Terminsuche im JAR reparieren

- [x] 3.1 Anbieterabfrage in beiden Fachagenten auf virtuelle Threads umstellen; die Terminsuche gelingt mit als JAR gestarteten Diensten

## 4. Gesamtsystem prüfen

- [x] 4.1 Alle Tests auf den neuen Versionen ausführen; alle 17 sind grün
- [x] 4.2 `scripts/smoke-test.sh` mit Postgres und echtem LLM ausführen; Zahnarzt- und Augenarzttermin werden gebucht

## Workflow follow-up

- Change nach deiner Abnahme archivieren; dadurch werden die drei Specs zum festen Bestand unter `openspec/specs/`.
