## Why

Das Portal zeigt A2A zwischen Orchestrator und Fachagenten und A2UI in MCP-Hosts. Vorführen lässt es sich aber noch nicht:
- Der Start braucht sieben Terminals, ein Ablauf für die Vorführung fehlt, und das Architekturbild kennt weder A2UI noch die MCP App.
- Beim Durchspielen in MCPJam zeigte sich ein Fehler im Entwurf: Klicks gehen über ein Tool, das nur die App sieht, am Modell des Hosts vorbei. Das Modell weiß deshalb nicht, was der Patient angeklickt hat. Nach einer Buchung per Klick fragte es bei der nächsten Bitte, welchen Zahnarzttermin es buchen soll.

Versuche in MCPJam haben das geklärt:
- Eine Meldung an den Host (`ui/update-model-context`) nimmt MCPJam an, gibt sie aber nicht ans Modell weiter.
- Ein Hinweis im Tool-Ergebnis erreicht das Modell zwar, es misstraute ihm aber oder überging ihn.
- Geht der Klick dagegen als Chat-Nachricht über das Modell (`ui/message`), führt das Modell den Dialog selbst und kennt jeden Schritt.

## What Changes

- **Klick als Chat-Nachricht:** Ein Klick in der MCP App schickt dem Host eine Nachricht des Patienten, etwa „Ich wähle Option 2.“. Das Modell ruft daraufhin `conversation_step` auf wie bei getipptem Text. Den Text legt der Fachagent in der Oberfläche fest; die App bleibt ein allgemeiner A2UI-Renderer.
- **BREAKING (MCP):** Das Tool `conversation_action` entfällt, ebenso der Klickweg im Orchestrator, der am Routing vorbeiführte. MCP-Clients, die es aufrufen, bekommen einen Fehler wie bei jedem unbekannten Tool. Nur die eigene App rief es auf.
- **A2UI nur für den Nutzer:** Die A2UI-Ressource im Tool-Ergebnis trägt `audience: ["user"]`, wie es der A2UI-Leitfaden für MCP empfiehlt. MCPJam beachtet den Hinweis nicht; andere Hosts können das rohe JSON damit aus dem Modellkontext lassen.
- **Startskript** `scripts/demo-stack.sh` mit `start`, `stop` und `status`:
  - `start` baut die JARs und startet Postgres, die vier Provider-Mocks, beide Fachagenten und den Orchestrator. Es wartet, bis alle bereit sind.
  - `stop` beendet genau die Prozesse, die `start` begonnen hat.
  - `status` zeigt, welcher Dienst läuft.
- **Vorführablauf im README:** Stack starten, MCPJam verbinden, im Chat einen Zahnarzttermin per Klick buchen, danach einen Augenarzttermin. Zu jedem Schritt steht, was man sieht. Dazu die Schritte für einen späteren Test in ChatGPT.
- **Architekturbild:** Das Mermaid-Diagramm und das Architekturdokument zeigen A2UI, die MCP App und den Weg eines Klicks über das Modell.
- **Links:** Die Dokumente verweisen relativ statt auf den alten absoluten Pfad `/Users/rst/git/rst-spring-ai-multi-agent/…`.
- **Bewertung:** `docs/a2ui-evaluation.md` bekommt die Ergebnisse der Versuche. Der Hinweis auf `_meta` ist schon entfernt.

Nicht enthalten: Änderungen an A2A und an der Dialoglogik der Fachagenten; der Test in echtem ChatGPT (braucht Tunnel und Developer Mode in deinem Konto); Container-Images für die Dienste.

## Capabilities

### New Capabilities
- `local-demo`: Den ganzen Stack lokal mit einem Befehl starten, seinen Zustand abfragen und ihn wieder stoppen.

### Modified Capabilities
- `appointment-ui`: Klicks gehen als Nachricht des Patienten über das Modell des Hosts statt über ein eigenes Tool; die A2UI-Ressource ist als nur für den Nutzer bestimmt gekennzeichnet.

## Impact

- Neu: `scripts/demo-stack.sh`.
- `a2ui-mcp-app`: Klicks per `ui/message` statt `conversation_action`.
- `specialist-agent-core`: Die Schaltflächen der Oberfläche tragen den Text, den ein Klick schickt.
- `orchestrator-service`: `conversation_action`, `click` und `sendAction` im A2A-Client entfallen; `audience` an der A2UI-Ressource.
- Unverändert: A2A, die A2UI-Klicks über A2A (`A2aRestClient.sendAction`, Vertragstests der Agenten), REST.
- Doku: `README.md`, `docs/medical-services-portal-architecture-plan.md`, `docs/medical-portal-architecture.mmd`, `docs/multi-agent-architecture-actual-plan.md` (nur Links), `docs/a2ui-evaluation.md`.
- Laufzeit: Postgres über `compose.yaml` mit der Datenbank `multiagent`; `OPENAI_API_KEY` für das Routing; MCPJam per `npx` für die Vorführung.
