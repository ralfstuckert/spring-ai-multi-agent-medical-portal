# Tasks

## 1. Startskript

- [x] 1.1 `scripts/demo-stack.sh start [--skip-build]`: Voraussetzungen prüfen (`OPENAI_API_KEY`, freie Ports, `docker`, `java`), bauen, Postgres und die sieben Dienste aus den JARs starten, auf Bereitschaft warten, MCP- und REST-Adresse nennen; scheitert ein Dienst, die gestarteten wieder beenden und sein Log-Ende zeigen
- [x] 1.2 `stop`: nur eigene Prozesse beenden (Prozess-ID aus `.demo/`, Kommandozeile geprüft), Postgres nur, wenn `start` ihn gestartet hat; `status`: je Dienst läuft/bereit und Log-Pfad
- [x] 1.3 `.demo/` in `.gitignore`
- [x] 1.4 Skript prüfen: Start aus sauberem Zustand, `status`, `stop`; Start mit belegtem Port und ohne API-Key wird abgelehnt; `status` nach Beenden eines Agenten; `stop` ohne laufenden Stack; Postgres lief vorher und läuft nach `stop` weiter

## 2. Klick über das Modell des Hosts

- [x] 2.1 Fachagenten: Jede Schaltfläche der Oberfläche trägt im Aktionskontext das Feld `message` („Ich wähle Option n.“, „Ja, bitte buchen.“, „Bitte nicht buchen.“); Tests der Oberfläche prüfen es
- [x] 2.2 App: Klick schickt `message` per `ui/message`, sperrt danach die Ansicht und zeigt „Gesendet: …“; ohne `message` beim Host oder bei Fehler den Text als Hinweis zeigen und Schaltflächen freigeben; `updateModelContext` und der Aufruf von `conversation_action` entfallen
- [x] 2.3 Orchestrator: Tool `conversation_action`, `ConversationOrchestratorService.click` und `A2aAgentClient.sendAction` entfernen; MCP-Tests anpassen (Tool fehlt in der Liste, Klick-Tests entfallen)
- [x] 2.4 A2UI-Ressource im Ergebnis von `conversation_step` mit `audience: ["user"]` kennzeichnen; MCP-Test prüft die Annotation
- [x] 2.5 In MCPJam prüfen: Zahnarzt per Klick wählen und buchen, danach Augenarzt erbitten; das Modell fragt nicht mehr nach dem Zahnarzttermin

## 3. Vorführung und Doku

- [x] 3.1 Den Vorführablauf (Zahnarzt per Klick, dann Augenarzt) mit dem Startskript im MCPJam-Chat einmal komplett durchspielen
- [x] 3.2 README: Abschnitt „Demo vorführen“ mit Start, MCPJam, Ablauf und was man in jedem Schritt sieht; Schritte für einen späteren Test in ChatGPT; „Lokaler Start“ verweist auf das Startskript; Hinweise auf `conversation_action` entfernen
- [x] 3.3 Mermaid-Diagramm in `docs/medical-portal-architecture.mmd` und im Architekturdokument um MCP-Host, MCP App und den Weg von A2UI und Klick erweitern; Abschnitt „Oberflächen mit A2UI“ im Architekturdokument
- [x] 3.4 Links in README und `docs/` auf relative Pfade umstellen; keine Verweise auf `/Users/rst/git/rst-spring-ai-multi-agent` mehr
- [x] 3.5 `docs/a2ui-evaluation.md`: Klickweg über das Modell beschreiben; Ergebnisse der Versuche in MCPJam (Modellkontext nicht weitergegeben, Hinweis im Ergebnis misstraut, `audience` nicht beachtet)

## 4. Gesamtsystem prüfen

- [x] 4.1 Mermaid-Syntax prüfen, mit deiner Zustimmung per `npx @mermaid-js/mermaid-cli`, sonst per Augenschein
- [x] 4.2 Alle Tests ausführen
- [x] 4.3 `scripts/smoke-test.sh` mit Postgres und echtem LLM ausführen; beide Buchungen gelingen
