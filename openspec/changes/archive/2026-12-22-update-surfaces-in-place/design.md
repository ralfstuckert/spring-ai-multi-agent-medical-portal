## Context

Der Klickweg aus Phase 5 steht in Git (Commit `5fc7da4`): das Tool `conversation_action` mit `visibility: ["app"]`, `ConversationOrchestratorService.click` und `A2aAgentClient.sendAction`. Phase 6 hat ihn durch Nachrichten per `ui/message` ersetzt. Der Versuch in Claude Desktop lief mit dem Phase-5-Weg, ergänzt um `updateModelContext` und die Oberfläche in `_meta` (siehe proposal.md).

Verhalten der Hosts, wie es die Versuche gezeigt haben:

| Host | Ressource im `content` an die App | `_meta` an die App | Modellkontext ans Modell |
|---|---|---|---|
| Claude Desktop | nein, Platzhaltertext (das Modell bekommt das JSON) | ja | ja |
| MCPJam 3.33.0 | ja (das Modell auch) | ja | nein, bestätigt und verworfen |
| ChatGPT | ungeprüft | laut Entwicklerberichten nein | laut Entwicklerberichten nein (Web) |

## Goals / Non-Goals

**Goals:**
- Eine Ansicht je Auftrag, die sich bei jedem Klick ändert, ohne Modellrunde.
- Das Modell kennt den Stand nach einem Klick in jedem Host, der den Modellkontext weitergibt.
- Dieselbe App läuft in Claude Desktop und MCPJam.

**Non-Goals:**
- Ersatzwege für Hosts, die den Modellkontext verwerfen.
- Die A2UI-Erweiterung `org.a2ui/ui` aushandeln oder ihre reservierten Tools anbieten.
- Ansichten über einen Auftrag hinaus wiederverwenden: Eine neue Bitte bekommt eine neue Ansicht.

## Decisions

**Oberfläche nur in `_meta`.** Der erste Entwurf schickte die Oberfläche zusätzlich als eingebettete Ressource mit `audience: ["user"]`, für Hosts ohne `_meta`. Der Durchlauf in Claude Desktop zeigte das Gegenteil des Gewollten: Claude gibt der App nur einen Platzhalter, dem Modell aber das volle A2UI-JSON. Das Modell schrieb daraus die Optionen als Tabelle, auch nachdem der Antworttext gekürzt war. MCPJam gibt die Ressource ebenfalls dem Modell. Beide Hosts geben `_meta` an die App und nicht ans Modell, also bleibt nur `_meta`. Verworfen:
- **`_meta` und Ressource:** Das Modell sieht die Optionen trotz `audience`.
- **`structuredContent`:** Das geht auch ans Modell, das wollen wir gerade vermeiden.

Der Schlüssel `org.a2ui/ui` mit `messages` folgt der A2UI-Erweiterung für MCP, damit ein Host, der sie eines Tages kann, dieselbe Form vorfindet.

**Eigenes Tool `conversation_action` statt `a2ui_action`.** Das reservierte Tool der A2UI-Erweiterung gehört zu einem Host, der A2UI selbst rendert und die Erweiterung aushandelt. Hier rendert die eigene App, und sie kennt die Unterhaltung. Den Namen ohne die übrige Erweiterung zu übernehmen, verspräche eine Konformität, die es nicht gibt. Das Tool übernimmt Parameter und Verhalten aus Phase 5: `conversationId`, `action`, `context`, `surfaceId`.

**Modellkontext mit dem Antworttext des Agenten.** Die App meldet nach jedem beantworteten Klick „Stand der Terminbuchung nach einem Klick des Patienten in der Ansicht: …“ mit dem `assistantMessage` des Ergebnisses. Eine neue Meldung ersetzt die alte, so liegt immer der neueste Stand vor. Im Versuch reichte das: Das Modell kannte die Buchung und prüfte sie im Portal nach. Verworfen:
- **Nachricht per `ui/message` als Rückfall:** MCPJam kündigt den Modellkontext an und verwirft ihn trotzdem. Die App kann das nicht erkennen, ein Rückfall griffe also gerade dort nicht. Er brächte nur einen zweiten Klickweg zurück.

**Ein Klick zur Zeit.** Während das Portal antwortet, nimmt die Ansicht keine Klicks an, danach wieder. Das war schon in Phase 5 so und verhindert doppelte Buchungen.

**Gekürzter Antworttext statt doppelter Liste.** Liegt eine Oberfläche im Ergebnis, ersetzt der Orchestrator im `assistantMessage` des MCP-Ergebnisses (Text und `structuredContent`) die Antwort des Agenten durch ihre erste Zeile und einen Verweis auf die Ansicht, etwa „Ich habe 4 Zahnarztoptionen gefunden. Die Terminansicht zeigt dem Patienten die Einzelheiten und nimmt seine Auswahl per Klick entgegen.“ Die erste Zeile ist auch die Überschrift der Oberfläche, Modell und Ansicht sagen also dasselbe. Der Verlauf der Unterhaltung behält die volle Antwort, `get_conversation_state` liefert sie bei Bedarf. REST und Clients ohne Ansicht bekommen sie unverändert. Verworfen:
- **Nur ein Hinweis im Ergebnis, die Liste bleibt:** In Claude Desktop und MCPJam schrieb das Modell die Optionen trotzdem als Tabelle; wer die Liste liest, schreibt sie auf.
- **Kürzen im Fachagenten:** Der Agent weiß nicht, ob der Host eine Ansicht zeigt; A2A und Dialoglogik bleiben unverändert.
- **Im gekürzten Text auf `get_conversation_state` verweisen:** Claude Haiku 5.5 rief es dann von sich aus auf und listete die Optionen wieder.

**Keine Nachrichten im Namen des Patienten.** Ohne die Optionen rief Claude Haiku 5.5 in MCPJam `conversation_step` mit einer selbst formulierten Nachricht auf („Bitte zeige mir die 4 Zahnarzttermine …“). Der Agent las die Zahl als Auswahl und merkte Option 4 vor. Die Beschreibung von `userMessage` verlangt deshalb die Nachricht des Patienten wörtlich und verbietet eigene Nachrichten, auch um Optionen zu sehen, weil das Portal jede Nachricht als Eingabe des Patienten nimmt.

**`message` an den Schaltflächen entfällt.** Das Feld hat ohne `ui/message` keinen Leser mehr. Name und Kontext der Aktionen bleiben, die A2A-Klicks nutzen sie.

**Vorführung mit Claude Desktop über `mcp-remote`.** Claude Desktop bindet lokale MCP-Server als Prozess ein. `npx -y mcp-remote http://localhost:8080/mcp` setzt das auf den HTTP-Endpunkt um und reicht die Ankündigung von MCP Apps durch. Das ist geprüft. Ein Tunnel ist nicht nötig. Das README zeigt den Eintrag für `claude_desktop_config.json` und dass Claude Desktop danach neu starten muss.

## Risks / Trade-offs

- [Hosts ohne Weitergabe des Modellkontexts, darunter MCPJam] → Die Ansicht funktioniert, das Modell kennt Klicks nicht. Bewertung und README nennen das. Der Patient kann jederzeit tippen.
- [Veralteter Text über der Ansicht: Das Modell schreibt seine Antwort vor den Klicks] → Der gekürzte Antworttext hält sie kurz. Ganz vermeiden lässt es sich nicht.
- [Das Modell kennt die Optionen nicht, wenn der Patient im Chat danach fragt] → Es kann sie über `get_conversation_state` nachlesen.
- [Ein Modell schreibt trotzdem eine Nachricht im Namen des Patienten, und der Agent deutet eine Zahl darin als Auswahl] → Die Tool-Beschreibung verbietet es; im Versuch hielt sich Claude Haiku 5.5 daran. Die Deutung von Zahlen im Agenten bleibt unverändert.
- [Claude Desktop zeigt die erste Ansicht erst nach über 30 Sekunden, das Portal antwortet in gut 3] → Ursache im Host nicht belegt; ein kürzerer Antworttext verkürzt sie, falls Claude die Ansicht erst nach seiner Antwort zeigt.
- [Hosts, die `_meta` nicht an die App geben, zeigen eine leere Ansicht] → Bei Claude Desktop und MCPJam nicht der Fall; ChatGPT ist ungeprüft. Der Antworttext bleibt in jedem Host lesbar.
- [`mcp-remote` ist ein Paket von Dritten und lädt bei jedem Start per `npx`] → Version im README nennen. Ohne `-y` fragt `npx` nach.
- [Claude zeigt eigene Antwortvorschläge unter der Antwort] → Nicht steuerbar, nur in der Vorführung erwähnen.
