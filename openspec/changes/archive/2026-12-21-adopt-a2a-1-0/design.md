# Design

## Context

Motivation: siehe proposal.md.

Heute baut `A2aSdkSupport` in `shared-kernel` Nachrichten und Tasks des SDK 0.3 von Hand. Jeder Aufruf liefert einen neuen, sofort fertigen Task, und die strukturierten Daten stecken in Metadaten. Der Orchestrator ruft per `RestTransport` auf und liest Phase und Fakten aus diesen Metadaten. Den Status `BOOKED` nutzt er, um die Unterhaltung auf `COMPLETED` zu setzen.

Geprüft in Spring AI Agent 0.8.1 und A2A-SDK 1.4.0:

- `AgentExecutorAdapter` ordnet die Kontext-ID der Session-ID und die Task-ID der Lauf-ID zu. Kommt eine Nachricht zu einem bestehenden Task, setzt er den Lauf mit `resumeRun` fort. Unterbricht der Lauf mit einer Liste von Parts, wird daraus eine Statusnachricht mit `input-required`. Ein beendeter Lauf liefert Artefakte und schließt den Task ab.
- Ob ein Task existiert, entscheidet der `TaskStore` des SDK. `AdvertisedAgent.of(...)` legt einen Speicher im Arbeitsspeicher an. Über den Record-Konstruktor lässt sich aber ein eigener `RequestHandler` mit eigenem `TaskStore` übergeben.
- Der Server bietet HTTP+JSON unter `/message:send` und weiteren Pfaden an, die Agent-Card unter `/.well-known/agent-card.json`.
- `A2ANativeRemoteAgent` gibt bei `input-required` nur den Statustext als Ausnahme weiter. Die Task-ID hält er im Zustand seines eigenen Laufs.

## Goals / Non-Goals

**Goals:**

- Ein Graph-Lauf ist ein A2A-Task, auch nach einem Neustart
- Rückfragen tragen Text und strukturierte Daten nach A2A 1.0
- Altes SDK und eigener Adapter entfallen

**Non-Goals:**

- Streaming, Push-Benachrichtigungen, gRPC oder JSON-RPC
- Abbrechen wartender Tasks aus dem Orchestrator
- Anzeige der Optionen in einer Oberfläche, das prüft Phase 5

## Decisions

### Graph direkt in A2A-Typen
Der Dialog-Graph nimmt `List<Part>` entgegen und liefert `List<Artifact>`, sodass `AdvertisedAgent` ihn ohne `ConvertingAgent` anbietet. Ein erster Knoten liest den Text aus den Parts. `warten` unterbricht mit einem Text-Part und einem Daten-Part (`AgentReply` als JSON) und liest beim Fortsetzen wieder den Text. `buchen` führt zum Ende des Graphs, das Ergebnis ist ein Artefakt mit beiden Parts.

Alternative: `ConvertingAgent` vor den bestehenden Graph setzen. Der kennt aber nur Ein- und Ausgabe, nicht die Nutzlast einer Unterbrechung, und die muss ohnehin aus Parts bestehen.

### Lauf endet nach der Buchung
Ein abgeschlossener Task passt zu A2A und zum Orchestrator, der die Unterhaltung danach schon heute auf `COMPLETED` setzt. Damit entfallen das Nachbuchen aus der alten Liste und das hohe Limit für Knotenausführungen aus Phase 3. Das Limit geht auf den Standardwert 100 zurück.

### Postgres-TaskStore
Ein `JdbcTaskStore` speichert jeden Task als JSON (`JsonUtil` des SDK) in `<schema>.a2a_tasks`, mit Kontext-ID und Status als eigenen Spalten für `list`. Der `RequestHandler` wird wie in `RequestHandlerUtils` gebaut, nur mit diesem Speicher.

Die Zwischenstände der Graph-Läufe bleiben in `agent_checkpoints`, jetzt mit der Task-ID als Schlüssel statt der Unterhaltungs-ID.

### Orchestrator nutzt das A2A-SDK direkt
Der Orchestrator nutzt den synchronen REST-Transport des SDK 1.4 (`RestTransport`, mit `A2ACardResolver`), in `shared-kernel` als `A2aRestClient` gekapselt und auch vom Playground genutzt:

- Die erste Nachricht geht mit der Unterhaltungs-ID als Kontext-ID und ohne Task-ID.
- Steht der Task auf `input-required`, speichert der Orchestrator die Task-ID im `workflowState.context` der Unterhaltung. Diese Daten liegen ohnehin schon in Postgres.
- Die nächste Nachricht an denselben Agenten geht mit dieser Task-ID. Nach `completed` wird die ID entfernt.
- Die Antwort setzt sich aus dem Text-Part und dem Daten-Part der Statusnachricht oder des Artefakts zusammen.
- Wechselt das Routing zu einem anderen Agenten, beginnt dort ein neuer Task. Der alte bleibt wartend stehen.

Alternative: `A2ANativeRemoteAgent`. Dagegen spricht dreierlei. Er liefert bei Rückfragen nur Text, die Daten müssten über Ereignisse des Laufs abgegriffen werden. Er bräuchte im Orchestrator einen eigenen Checkpoint-Speicher, um die Task-ID über Nachrichten hinweg zu halten. Und er unterstützt in 0.8.1 nur JSON-RPC. Der Orchestrator selbst ist kein Agent-Graph, der SDK-Client passt deshalb besser.

### Nur HTTP+JSON
Dieser Transport entspricht dem heutigen REST-Weg. Die Autokonfiguration für JSON-RPC und gRPC wird nicht eingebunden.

### Tabelle `sessions` löschen
Eine eigene Migration V4 löscht sie. Sie wird seit Phase 3 nicht mehr genutzt, und das Proposal kündigt das Löschen an.

## Risks / Trade-offs

- [Daten-Part oder Task-JSON lassen sich mit dem SDK nicht sauber speichern oder lesen] → Spike am Anfang: Server mit Postgres-TaskStore, Rückfrage mit Daten-Part, Fortsetzen nach Neustart, abgelesen mit dem SDK-Client. Scheitert er, halte ich an und melde mich.
- [Spring AI Agent nutzt intern den Executor und Timeouts des SDK, die per Reflection gesetzt werden] → Die Werte aus `RequestHandlerUtils` werden übernommen, und die Tests laufen gegen den echten HTTP-Endpunkt.
- [Verhaltensabweichungen außer den gewollten] → Fachlicher Vergleich mit der Aufzeichnung aus Phase 3: gleiche Texte und Daten je Schritt. Abweichungen nur dort, wo nach einer Buchung neu begonnen wird.
- [Zwei SDK-Versionen im Build] → Das alte SDK wird im selben Change vollständig entfernt. Eine Regel des Maven Enforcer verbietet `io.github.a2asdk` in allen Modulen.

## Migration Plan

Mit dem Update laufen V3 (Tabelle `a2a_tasks`) und V4 (Tabelle `sessions` löschen) in beiden Fachagenten. Wartende Unterhaltungen beginnen neu, weil sich der Schlüssel der Zwischenstände ändert. Ein Zurückrollen per Commit stellt die Tabelle `sessions` nicht wieder her, der alte Stand braucht sie aber nicht.
