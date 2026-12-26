# Tasks

## 1. Registry

- [x] 1.1 Modul `agent-registry-service` anlegen (Port 9083, nur `127.0.0.1`, Health-Endpunkt) und im Eltern-POM eintragen; ein Test startet den Kontext, `mvn clean verify` läuft
- [x] 1.2 Anmeldungen im Arbeitsspeicher mit `Clock`: anmelden, ersetzen, verlängern, abmelden, ablaufen; Unit-Tests mit gestellter Uhr decken jeden Fall ab, auch gleichzeitige Zugriffe
- [x] 1.3 Endpunkte `POST /v1/agents`, `POST /v1/agents/{id}/heartbeat`, `DELETE /v1/agents/{id}`; Tests über HTTP prüfen 201, 400, 401 und 404 mit Begründung nach `specs/agent-registry/spec.md`
- [x] 1.4 `GET /.well-known/ai-catalog.json` mit Medientyp `application/ai-catalog+json`; Tests prüfen Aufbau, leeren Katalog, erhaltene unbekannte Felder und dass kein Token darin steht
- [x] 1.5 Modul, Port, Endpunkte und Testklassen in `docs/entwicklung.md` beschreiben, mit `curl`-Aufruf für den Katalog; der Aufruf ist gegen die laufende Registry ausgeführt

## 2. Fachagenten melden sich an

- [x] 2.1 Agent-Card in `shared-kernel` als JSON schreiben und lesen; ein Test belegt, dass Name, Skills, Adresse und A2UI-Erweiterung erhalten bleiben
- [x] 2.2 `AgentRegistrar` in `specialist-agent-core`, einstellbar über `app.specialist.registry-url`, Gültigkeit und Abstand der Lebenszeichen; Tests gegen einen lokalen Ersatzserver: Anmeldung nach dem Start, Lebenszeichen, neue Anmeldung nach 401 und 404, Wiederholung bei fehlender Registry, Abmeldung beim Beenden, keine Anmeldung ohne URL
- [x] 2.3 `registry-url` in den `application.yml` beider Fachagenten eintragen und in `docs/entwicklung.md` nennen, was ein neuer Fachagent braucht; von Hand geprüft: beide stehen im Katalog, nach einem Neustart der Registry spätestens 10 Sekunden später wieder

## 3. Orchestrator findet Agenten

- [x] 3.1 `AgentRegistry` mit Implementierung über den Katalog, `HttpA2aAgentClient` umstellen, `agent-base-urls` durch `app.orchestrator.registry-url` ersetzen; Tests gegen einen lokalen Ersatzserver: neuer Agent, weggefallener Agent, geänderte Card, fremder Typ, unlesbare Card, nicht erreichbare Registry mit und ohne letzten Stand
- [x] 3.2 Antwort ohne angemeldete Fachagenten; Tests belegen, dass das Sprachmodell nicht gefragt wird, beide Nachrichten im Verlauf stehen und ein begonnener Dialog danach weitergeht
- [x] 3.3 Router-Prompt um die Regel für Anliegen ohne passenden Agenten ergänzen; `LlmConversationAgentRouterTest` läuft, die Wirkung mit echtem Sprachmodell prüft 5.1

## 4. Starten und Vorführen

- [x] 4.1 `demo-stack.sh` startet und prüft die Registry und wartet, bis beide Fachagenten im Katalog stehen; von Hand geprüft: `start`, `status`, `stop`, belegter Port 9083
- [x] 4.2 `demo-stack.sh start <dienst>` und `stop <dienst>`, dazu „Einen einzelnen Dienst neu starten“ in `docs/entwicklung.md` anpassen; von Hand geprüft: Augenarzt-Agent stoppen und starten, unbekannter Name, schon laufender Dienst, danach `stop` für den ganzen Stack
- [x] 4.3 `docs/vorfuehrung.md`: Der Augenarzt-Agent kommt beim Wechsel des Fachgebiets dazu, mit Sprechtext zur Registry und zur Freigabe im produktiven Betrieb, kürzerer Fassung ohne Stoppen und Hilfe, wenn ein Agent nicht angemeldet ist; der Ablauf ist in Claude Desktop durchgespielt, wofür der Nutzer gebraucht wird
- [x] 4.4 `docs/a2a-und-a2ui.md`: erklären, wie sich Agenten finden, und den Abschnitt „So wäre es produktiv“ nach design.md ergänzen; alle Aussagen zur Demo sind mit dem Code abgeglichen
- [x] 4.5 README und Übersichtsbild um die Registry ergänzen; das Bild ist mit `d2` neu erzeugt und angesehen

## 5. Prüfung im Zusammenspiel

- [x] 5.1 `smoke-test.sh` startet die Registry, prüft Port 9083 und wartet auf beide Fachagenten im Katalog; neu sind ein unklares Anliegen und der Ablauf „Augenarzt-Agent gestoppt, Augenarzttermin angefragt, Agent gestartet, noch einmal gefragt“ in einer Unterhaltung; er läuft mit OpenAI und mit Claude je dreimal ohne Fehler (braucht beide API-Keys)
- [x] 5.2 Ausfälle von Hand prüfen: Registry während einer Unterhaltung stoppen, danach auswählen und buchen; beide Agenten stoppen und eine Nachricht schicken; Augenarzt-Agent mit `kill -9` beenden und den Katalog nach 15 Sekunden abrufen
