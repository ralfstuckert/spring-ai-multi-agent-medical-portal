# Tasks

## 1. Spike

- [x] 1.1 Spike: Der Orchestrator liefert eine handgeschriebene A2UI-1.0-Oberfläche (Liste mit Schaltflächen, Basis-Katalog) als MCP App mit gebündeltem `@a2ui/lit`; MCPJam stellt sie dar, ein Klick kommt als Tool-Aufruf am Server an; der Server erkennt die Ankündigung von MCP Apps; ein eigener `AgentExecutor` gibt Nachrichten-Metadaten an den Graph weiter. Bei Fehlschlag anhalten und melden

## 2. Fachagenten

- [x] 2.1 Agent-Card nennt die A2UI-Erweiterung 1.0 mit dem Basis-Katalog; Vertragstest prüft das
- [x] 2.2 Ankündigung über den eigenen `AgentExecutor` auswerten; Vertragstests: ohne Ankündigung keine A2UI-Teile, mit Ankündigung gleicher Text und gleiche Daten plus Oberfläche
- [x] 2.3 Oberflächen für Suchergebnisse, vorgemerkte Option, Buchung und übrige Schritte erzeugen; Tests prüfen Komponenten und Schaltflächen je Schritt
- [x] 2.4 Klicks in Eingaben übersetzen; Tests: Auswahl per Klick wie "2", Buchen per Klick schließt den Task ab, unpassender Klick wie die entsprechende Eingabe

## 3. MCP App und Orchestrator

- [x] 3.1 Modul `a2ui-mcp-app`: Seite mit Vite zu einer HTML-Datei bauen, über Maven angestoßen, Versionen per Lock-Datei; der Build ohne `clean` und ab `clean` gelingt
- [x] 3.2 `A2aRestClient` und `A2aProtocol` um Ankündigung, A2UI-Teile und Klicks erweitern
- [x] 3.3 MCP-Server: UI-Ressource, `_meta` an `conversation_step`, A2UI im Ergebnis nur bei MCP Apps, Tool `conversation_action`; MCP-Tests für Ressource, Ergebnis mit und ohne MCP Apps und Klick ohne Routing
- [x] 3.4 In MCPJam (Browser-Ansicht) mit laufenden Diensten einen Zahnarzt- und einen Augenarzttermin allein per Klick buchen

## 4. Bewertung und Doku

- [x] 4.1 `docs/a2ui-evaluation.md`: Stand, Erfahrungen aus dem Prototyp, Verhalten in MCPJam (und ChatGPT, falls von dir geprüft), Aufwand, Umfang im Modellkontext, Alternativen und Empfehlung
- [x] 4.2 README: MCP App mit A2UI, Prüfung mit MCPJam, Hinweis zu ChatGPT, Verweis auf die Bewertung

## 5. Gesamtsystem prüfen

- [x] 5.1 Aufzeichnung aus Phase 4 wiederholen (ohne Ankündigung, MCP-Client ohne MCP Apps): Antworten identisch
- [x] 5.2 Alle Tests ausführen, auch einen Folgebuild ohne `clean`
- [x] 5.3 `scripts/smoke-test.sh` mit Postgres und echtem LLM ausführen; beide Buchungen gelingen

## Workflow follow-up

- Optional: Test in ChatGPT über einen öffentlichen Tunnel durch dich.
- Change nach deiner Abnahme archivieren.
