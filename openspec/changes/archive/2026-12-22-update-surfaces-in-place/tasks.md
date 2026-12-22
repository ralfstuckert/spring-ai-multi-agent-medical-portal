# Tasks

## 1. Portal

- [x] 1.1 Tool `conversation_action` (nur für die App sichtbar), `ConversationOrchestratorService.click` und `A2aAgentClient.sendAction` aus Phase 5 zurückholen; MCP-Tests: Klick erreicht den zugewiesenen Agenten ohne Routing, Klick vor der Zuweisung ist ein Tool-Fehler, Tool nur für die App sichtbar
- [x] 1.2 Tool-Ergebnis mit Oberfläche: A2UI nur in `_meta["org.a2ui/ui"].messages`, keine Ressource im `content`; MCP-Test prüft `_meta`, dass `content` nur den Antworttext hat, und dass ein Client ohne MCP Apps nichts davon bekommt
- [x] 1.4 Antworttext mit Oberfläche auf die erste Zeile und den Verweis auf die Ansicht kürzen (Text und `structuredContent`), Verlauf unverändert; MCP-Tests: gekürzter Text mit Ansicht, volle Liste ohne Ansicht und in `get_conversation_state`
- [x] 1.3 Feld `message` an den Schaltflächen entfernen (`AppointmentActions`, `AppointmentSurface`); Vertragstests der Agenten angepasst und grün

## 2. MCP App

- [x] 2.1 Klick per `callServerTool` an `conversation_action`, Antwort in derselben Ansicht, ein Klick zur Zeit; `ui/message` und die Sperre nach dem Klick entfernen
- [x] 2.4 Tool-Fehler eines Klicks in der Ansicht anzeigen, die Ansicht bleibt bedienbar (mit einem Test-Host geprüft, der einen Tool-Fehler liefert)
- [x] 2.2 Oberfläche aus `_meta` lesen, Lesen der Ressource entfernen
- [x] 2.3 Nach jedem Klick den Antworttext per `updateModelContext` melden; ohne Fähigkeit oder bei Fehler bleibt die Ansicht bedienbar (mit einem Test-Host ohne Modellkontext geprüft)

## 3. Prüfen in den Hosts

- [x] 3.1 MCPJam: Zahnarzt wählen und buchen in einer Ansicht; im Raw-Blick festhalten, ob `_meta` und Hinweis ans Modell gehen
- [x] 3.2 Claude Desktop über `mcp-remote`: Zahnarzt wählen und buchen in einer Ansicht, danach Augenarzt erbeten; das Modell kennt die Buchung und listet die Optionen nicht doppelt (Durchlauf durch dich, Ergebnis festgehalten)

## 4. Doku

- [x] 4.1 README: „Demo vorführen“ mit Claude Desktop (Eintrag für `claude_desktop_config.json` mit `mcp-remote`, Neustart, Ablauf, was man sieht); MCPJam als Werkzeug zum Prüfen mit seiner Grenze; MCP-Abschnitt mit `conversation_action` und `_meta`
- [x] 4.2 Architekturbild in beiden Dateien und Abschnitt „Oberflächen mit A2UI“ auf den Klick per Tool und den Modellkontext umstellen; Diagramme identisch
- [x] 4.3 `docs/a2ui-evaluation.md`: Vergleich der Hosts, Lehre zum Transport (`content` gegen `_meta`), Weg über `ui/message` zum heutigen Entwurf

## 5. Gesamtsystem

- [x] 5.1 Alle Tests ausführen
- [x] 5.2 `scripts/smoke-test.sh` mit Postgres und echtem LLM; beide Buchungen gelingen
