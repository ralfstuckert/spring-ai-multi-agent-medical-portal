# Tasks

## 1. Umschalten

- [x] 1.1 `spring-ai-starter-model-anthropic` in `specialist-agent-core` und `orchestrator-service` aufnehmen; Auswahl, Modell, Zeitlimit und Key für beide Anbieter in die drei `application.yml` und die Test-Konfigurationen eintragen; `mvn clean verify` läuft ohne API-Key
- [x] 1.2 Testhilfen in `shared-kernel` als Test-JAR bereitstellen: Ersatzserver für die Claude API und Modell-Konfiguration eines Dienstes; `mvn -DskipTests package` läuft weiter durch
- [x] 1.3 Tests in allen drei Diensten: ohne Angabe gibt es nur das Modell von OpenAI mit `gpt-5-mini`, mit `anthropic` nur das von Claude mit `claude-haiku-5-5`, auch ohne `OPENAI_API_KEY`; ein anderes Modell lässt sich über die Umgebung setzen
- [x] 1.4 Tests für Stadt und Datum gegen den Ersatzserver: eine Antwort mit Denkschritt wird gelesen, die Anfrage enthält weder Temperatur noch `top_p` oder `top_k`, eine abgelehnte führt zur Bitte um Wiederholung und die Stadt bleibt erhalten
- [x] 1.5 `LlmConversationAgentRouterTest` neu anlegen: Weitergabe, Rückfrage, unbekannter Agent, unlesbare Antwort; dazu gegen den Ersatzserver eine Antwort mit Denkschritt und eine abgelehnte

## 2. Starten und Dokumentation

- [x] 2.1 `scripts/language-model.sh` prüft `MEDICAL_LLM` und den passenden Key; `demo-stack.sh` und `smoke-test.sh` nutzen es vor dem Build und nennen den Anbieter; von Hand geprüft: Key fehlt ohne Angabe und mit `anthropic`, unbekannter Wert, `anthropic` mit Platzhalter als Key (alle Dienste werden bereit)
- [x] 2.2 README, `docs/entwicklung.md` und `docs/vorfuehrung.md` beschreiben die Wahl, die Keys und die neuen Testklassen; die Befehle darin sind ausgeführt

## 3. Prüfung mit echten Modellen (braucht beide API-Keys)

- [x] 3.1 `scripts/smoke-test.sh` einmal mit OpenAI und fünfmal mit `MEDICAL_LLM=anthropic` ohne Fehler
- [x] 3.2 Am laufenden Stack mit beiden Anbietern die Beispielsätze aus `appointment-booking` (Wochentag, Stadt ohne Präposition, Gruß, Korrektur, vergangenes Datum) und eine unklare Anfrage an den Orchestrator schicken; Fachagent, Stadt und Datum stimmen überein; nötige Änderungen an Prompts mit beiden Anbietern erneut prüfen
- [x] 3.3 Dauer der Gesprächsschritte aus 3.2 mit beiden Anbietern messen und in design.md eintragen
