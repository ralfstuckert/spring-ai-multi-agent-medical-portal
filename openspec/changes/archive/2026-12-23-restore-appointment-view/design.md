# Design

## Context

Motivation: siehe proposal.md, Why. Der heutige Stand:

- Die App hält Oberfläche und `conversationId` nur im Speicher. Beim Laden gibt ihr der Host das Ergebnis des ursprünglichen `conversation_step`, also die ersten Suchergebnisse. Ergebnisse von `conversation_action` kennt der Host nicht als Teil des Chats.
- Das Portal speichert die Unterhaltung in `orchestrator.conversations`, die Oberfläche aber nicht. Nach der Buchung ist der A2A-Task beendet, der Agent kann sie nicht noch einmal liefern.
- `ConversationOrchestratorService.click` prüft nur auf `CANCELLED`. Nach der Buchung gibt es keinen wartenden Task, der Klick startet also einen neuen Dialog. Der fragt nach Stadt und Datum, und der Status wird `ACTIVE`.

Der Versuch in Claude Desktop 19.56994.0 am 22.12.2026, mit Logging im Portal und Meldungen aus der App:

| Zeit | Ereignis | App geladen | Gezeigt |
|---|---|---|---|
| 18:13:14 | Ansicht erschien eingeklappt, der Patient klappt sie auf | ja | Suchergebnisse |
| 18:13:47 | erster Wechsel zurück, `DPA-2` war vorgemerkt | ja | Suchergebnisse |
| 18:14:01 | zweiter Wechsel zurück, `DPA-1` war gebucht | ja | Suchergebnisse |

Der Host gibt der App bei jedem Laden das erste Ergebnis. Den Speicher für Ansichten (`viewState`) bietet er nicht an, und beim Wechsel meldet er der App ihr Ende nicht. Eine eingeklappte Ansicht lädt er erst beim Aufklappen. Vermutlich erklärt das auch einen Durchlauf um 18:10, in dem er die App nie anforderte.

## Goals / Non-Goals

**Goals:**
- Nach jedem Laden zeigt die Ansicht den Stand, den das Portal kennt.
- Die Lösung hängt nicht von optionalen Fähigkeiten des Hosts ab.
- Die Oberfläche bleibt dem Modell und REST verborgen.

**Non-Goals:**
- Mehrere gleichzeitig sichtbare Ansichten derselben Unterhaltung live abgleichen. Eine ältere Ansicht holt den Stand beim nächsten Laden.
- Verhalten nach `cancel_conversation` ändern.

## Decisions

**Das Portal speichert die letzte Oberfläche.** Eine neue Spalte `surface` (Text mit JSON, darf leer sein) hält die A2UI-Nachrichten der letzten Agentenantwort. Jede Antwort eines Agenten ersetzt sie, eine Antwort ohne Oberfläche leert sie. Eine Rückfrage des Orchestrators lässt sie stehen, weil der Dialog des Agenten dabei weiter wartet. Die Oberfläche kommt nicht in `ConversationSnapshot`, denn der geht an REST, SSE und das Modell. Verworfen:
- **Im Host speichern (`ui/set-view-state`):** Das SDK kennt es, Claude Desktop bietet es unserer App aber nicht an. Eine zweite Ansicht derselben Unterhaltung hätte außerdem ihren eigenen, veralteten Stand.
- **Vom Agenten neu holen:** Nach der Buchung ist der Task beendet. Vorher wäre eine Anfrage eine neue Eingabe in den Dialog.
- **Im Orchestrator aus den Daten bauen:** Die Oberfläche beschreiben die Fachagenten, das soll so bleiben.

**Eigenes Tool `conversation_view`.** Es hat `visibility: ["app"]`, ist als nur lesend gekennzeichnet und nimmt `conversationId`. Das Ergebnis hat die Form von `conversation_action`: Stand der Unterhaltung und Oberfläche in `_meta["org.a2ui/ui"].messages`. Die App verarbeitet es mit demselben Code. `get_conversation_state` um die Oberfläche zu erweitern schied aus, weil es ein Tool für das Modell ist.

**Die App fragt bei jedem Laden.** Sie kann das erste Laden nicht vom Neuladen unterscheiden. Nach dem Ergebnis des Hosts ruft sie `conversation_view` auf und zeigt erst danach etwas an, sonst blitzten alte Zeiten auf und wären anklickbar. Scheitert der Aufruf, dauert er länger als zwei Sekunden oder liefert er keine Oberfläche, zeigt sie die Oberfläche aus dem Ergebnis des Hosts, also das heutige Verhalten. Eine verspätete Antwort verwirft sie. An das Modell meldet sie beim Laden nichts, denn es hat sich nichts geändert.

**Klick nach der Buchung zeigt die Buchung.** Ist die Unterhaltung `COMPLETED`, ruft `click` den Agenten nicht auf und schreibt nichts in den Verlauf. Es antwortet mit dem letzten Stand und der gespeicherten Oberfläche. Eine veraltete Ansicht springt so auf die Buchung. Ein Tool-Fehler schied aus: Die alten Zeiten blieben stehen und der Patient würde es noch einmal versuchen. Eine neue Nachricht im Chat darf in derselben Unterhaltung weiterhin einen neuen Dialog beginnen.

## Risks / Trade-offs

- [Claude Desktop klappt die Ansicht ein oder lädt sie nicht] → Nicht vom Portal steuerbar; README und Bewertung nennen es. Der Patient klappt sie auf oder schreibt im Chat.
- [Ein zusätzlicher Aufruf bei jedem Laden] → Er liest nur eine Zeile aus Postgres. Die Grenze von zwei Sekunden begrenzt die Wartezeit.
- [Ist das Portal beim Neuladen aus, erscheinen wieder die ersten Suchergebnisse] → Klicks scheitern dann ohnehin sichtbar. Läuft es wieder, führt ein Klick nach der Buchung zur Buchung.
- [Vor der Migration begonnene Unterhaltungen haben keine Oberfläche] → Sie verhalten sich wie heute.
- [Zwei Unterhaltungen in einem Chat] → Jede Ansicht fragt mit ihrer eigenen `conversationId`.

## Migration Plan

Flyway ergänzt die Spalte beim Start, sie darf leer sein. Ein älterer Stand des Orchestrators läuft mit der zusätzlichen Spalte weiter, ein Rückbau braucht keine Datenmigration.
