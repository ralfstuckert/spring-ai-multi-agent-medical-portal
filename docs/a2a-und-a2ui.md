# A2A und A2UI: vom Fachagenten bis in den Chat

Dieses Dokument erklärt die beiden Ideen, um die es in der Demo geht:

- **A2A** (Agent2Agent) ist ein offenes Protokoll, über das Agenten miteinander sprechen. Hier gibt ein Orchestrator Anliegen an Fachagenten weiter.
- **A2UI** ist ein Format, in dem ein Agent seine Oberfläche als Daten beschreibt. Hier kommt die Terminansicht vom Fachagenten und erscheint im Chat, ohne dass das Portal ihren Inhalt kennt.

Es richtet sich an Entwickler, die das Muster verstehen oder übernehmen wollen. Wie man die Demo startet, steht im [README](../README.md).

![Zwei Fachagenten in einem Chat: Claude Desktop zeigt die Augenarzttermine und kennt die Zahnarztbuchung](images/claude-desktop-zwei-fachgebiete.png)

## Wer macht was

| Teil | Aufgabe | Kennt nicht |
|---|---|---|
| **Host**, etwa Claude Desktop | Führt den Chat, ruft Tools auf und zeigt die Ansicht | Fachagenten, A2A, A2UI |
| **MCP App** (`a2ui-mcp-app`) | HTML-Seite im Host, zeichnet A2UI und meldet Klicks | Termine, Fachgebiete, Dialog |
| **Orchestrator** (`orchestrator-service`) | Einziger Eingang, wählt den Fachagenten und reicht Nachrichten und Oberflächen weiter | Inhalt der Oberflächen |
| **Fachagenten** (`dentist-agent-service`, `ophthalmologist-agent-service`) | Führen den Dialog, suchen, buchen und beschreiben ihre Oberfläche | Host und Chat |
| **Anbieter** (`provider-mcp-mock`) | Liefern Termine und nehmen Buchungen an; in der Demo sind es Attrappen mit festen Daten | alles andere |

Der Host spricht mit dem Orchestrator über **MCP** (Model Context Protocol), das Protokoll, mit dem Chat-Programme fremde Tools einbinden. Auch die Fachagenten rufen ihre Anbieter über MCP auf. Zwischen Orchestrator und Fachagenten liegt A2A.

**Wo ein Sprachmodell arbeitet:** Das Modell des Hosts führt den Chat. Der Orchestrator wählt mit einem Modell den Fachagenten. Der Fachagent liest mit einem Modell Stadt und Datum aus der Nachricht. Welcher Termin vorgemerkt und wann gebucht wird, entscheidet der Fachagent nach festen Regeln, ohne Modell.

## Von der Frage zur Ansicht

```mermaid
sequenceDiagram
    actor P as Patient
    participant H as Host<br/>mit Sprachmodell
    participant V as MCP App im Host
    participant O as Orchestrator
    participant F as Zahnarzt-Agent
    participant A as Zwei Anbieter

    P->>H: „Ich brauche morgen einen<br/>Zahnarzttermin in Berlin.“
    H->>O: MCP: conversation_step
    O->>F: Agent-Card lesen
    F-->>O: Name, Fähigkeiten, „kann A2UI“
    Note over O: Sprachmodell wählt<br/>den Zahnarzt-Agenten
    O->>F: A2A: Nachricht + „Aufrufer kann A2UI zeigen“
    Note over F: Sprachmodell liest<br/>Stadt und Datum
    F->>A: MCP: Termine suchen
    A-->>F: freie Zeiten
    F-->>O: A2A: Task wartet auf Eingabe<br/>Text + Daten + A2UI-Oberfläche
    O-->>H: MCP-Ergebnis: kurzer Text fürs Modell,<br/>Oberfläche in _meta
    H->>V: App laden, Ergebnis übergeben
    V->>O: MCP: conversation_view
    O-->>V: letzter Stand der Oberfläche
    V-->>P: Karten mit freien Zeiten
    H-->>P: kurze Antwort im Chat
```

### 1. Den passenden Agenten finden

Jeder Fachagent veröffentlicht eine **Agent-Card**. Das ist eine Art Visitenkarte mit Name, Fähigkeiten, Adresse und unterstützten Erweiterungen:

```bash
bash scripts/a2a-curl-demo.sh dentist-card
```

Gekürzt sieht sie so aus:

```json
{
  "name": "dentist-agent-service",
  "description": "A2A dentist specialist for the medical services portal.",
  "skills": [
    { "id": "search_dentist_appointments", "name": "Search dentist appointments" },
    { "id": "book_dentist_appointment", "name": "Book dentist appointment" }
  ],
  "capabilities": {
    "extensions": [{ "uri": "https://a2ui.org/a2a-extension/a2ui/v1.0", "required": false }]
  },
  "supportedInterfaces": [
    { "protocolBinding": "HTTP+JSON", "protocolVersion": "1.0", "url": "http://localhost:8081" }
  ]
}
```

Der Orchestrator kennt nur die Adressen aus `app.orchestrator.agent-base-urls`. Welches Fachgebiet dahintersteckt, liest er aus den Cards. Sein Sprachmodell bekommt sie zusammen mit dem Gesprächsverlauf und entscheidet: an genau einen Agenten weitergeben oder zurückfragen. Der Code dazu steht in [ConversationAgentRouter.kt](../orchestrator-service/src/main/kotlin/com/rst/multiagent/orchestrator/ConversationAgentRouter.kt).

### 2. Die Oberfläche anfordern

Ein Fachagent schickt eine Oberfläche nur, wenn der Aufrufer sie darstellen kann. Diese Ankündigung läuft durch zwei Protokolle:

1. Der Host meldet beim Verbinden, dass er **MCP Apps** unterstützt, also HTML-Seiten eines MCP-Servers im Chat zeigen kann.
2. Der Orchestrator kündigt daraufhin in den Metadaten seiner A2A-Nachricht A2UI an.

```json
{
  "message": {
    "role": "ROLE_USER",
    "contextId": "…",
    "parts": [{ "text": "Morgen Zahnarzt in Berlin" }],
    "metadata": {
      "a2uiRendererCapabilities": {
        "1.0": {
          "supportedCatalogIds": ["https://a2ui.org/specification/v1_0/catalogs/basic/catalog.json"]
        }
      }
    }
  }
}
```

Der genannte Katalog legt fest, welche Bausteine erlaubt sind, etwa Text, Karte, Schaltfläche und Bild. Fehlt die Ankündigung, bleibt es bei Text und Daten. So funktionieren auch REST und Hosts ohne MCP Apps.

### 3. Die Antwort des Fachagenten

Die Antwort besteht aus drei Teilen (in A2A „Parts“):

| Part | Inhalt | Für wen |
|---|---|---|
| Text | „Ich habe 13 Zahnarzttermine in 4 Praxen gefunden: …“ mit allen Zeiten | Clients ohne Ansicht, Gesprächsverlauf |
| Daten, `kind: agent-reply` | Dialogphase, erkannte Angaben, Termine, Buchung | Orchestrator |
| Daten, `application/a2ui+json` | Die Oberfläche | MCP App |

Die Oberfläche ist eine flache Liste von Bausteinen, die über ihre IDs aufeinander verweisen. Hier ist sie stark gekürzt:

```json
{
  "version": "1.0",
  "createSurface": {
    "surfaceId": "appointment-42271142-…",
    "catalogId": "https://a2ui.org/specification/v1_0/catalogs/basic/catalog.json",
    "components": [
      { "id": "practice_1_title", "component": "Text", "text": "#### Praxis Mitte Berlin", "variant": "body" },
      {
        "id": "practice_1_slot_1",
        "component": "Button",
        "child": "practice_1_slot_1_label",
        "action": { "event": { "name": "select_option", "context": { "optionId": "DPA-1" } } }
      }
    ],
    "metadata": { "extensions": { "portalAccentHue": 185 } }
  }
}
```

Es ist kein HTML und kein Skript dabei. Der Agent sagt, *was* zu sehen ist, die App bestimmt, *wie* es aussieht. Gebaut wird die Oberfläche in [AppointmentSurface.kt](../specialist-agent-core/src/main/kotlin/com/rst/multiagent/specialist/AppointmentSurface.kt).

### 4. Der Weg durch den Host

Die geprüften Hosts zeichnen A2UI nicht selbst. Deshalb bringt der Orchestrator den Zeichner mit: Am Tool `conversation_step` steht ein Verweis auf die MCP App `ui://medical-portal/appointment`. Der Host lädt diese HTML-Seite in einen abgeschotteten Rahmen und übergibt ihr das Tool-Ergebnis.

Das Ergebnis ist zweigeteilt:

- **Für das Sprachmodell** stehen im Inhalt nur die erste Zeile der Antwort, ein Hinweis auf die Ansicht und die wichtigsten Angaben wie Stadt und Datum. Bekäme das Modell alle Termine, schriebe es sie leicht noch einmal als Tabelle in den Chat.
- **Für die App** liegt die Oberfläche in `_meta["org.a2ui/ui"].messages`. Die geprüften Hosts geben `_meta` an die App, aber nicht an das Modell.

## Ein Klick

Ein Klick auf eine Uhrzeit geht am Sprachmodell vorbei. Er ist dadurch schnell, und kein Modell kann ihn umdeuten.

```mermaid
sequenceDiagram
    actor P as Patient
    participant V as MCP App im Host
    participant H as Host<br/>mit Sprachmodell
    participant O as Orchestrator
    participant F as Zahnarzt-Agent

    P->>V: klickt auf 09:10
    V->>O: MCP: conversation_action<br/>select_option, DPA-1
    Note over O: Agent steht schon fest,<br/>keine neue Auswahl
    O->>F: A2A: Klick im wartenden Task
    Note over F: wirkt wie die<br/>Eingabe „DPA-1“
    F-->>O: vorgemerkt + neue Oberfläche
    O-->>V: neue Oberfläche in _meta
    V-->>P: „Passt dieser Termin?“ in derselben Ansicht
    V->>H: ui/update-model-context:<br/>„Ich habe DPA-1 … vorgemerkt“
    Note over H: keine Modellrunde,<br/>gelesen wird es mit der<br/>nächsten Nachricht
```

Technisch laufen auch die Aufrufe der App über den Host. Er reicht sie nur durch, deshalb fehlt dieser Umweg im Bild.

- **Nur die App soll das Tool nutzen.** `conversation_action` ist als `visibility: ["app"]` gekennzeichnet. Das Modell soll nicht selbst klicken.
- **Ein Klick wirkt wie eine Eingabe.** Eine Uhrzeit steht für die Kennung des Termins, „Termin buchen“ für „ja“, „Andere Praxis“ für „nein“. Der Dialog im Fachagenten braucht deshalb keinen zweiten Weg für Klicks.
- **Das Modell bleibt auf dem Laufenden.** Ohne die Meldung am Ende wüsste es nichts von der Buchung. Das erste Bild zeigt das Ergebnis: Claude nennt die Referenz des Zahnarzttermins, obwohl dieser per Klick gebucht wurde. Claude Desktop gibt die Meldung weiter, MCPJam verwirft sie.

## Ein Dialog ist ein Task

A2A kennt **Tasks**: Aufgaben mit einer ID und einem Zustand. In der Demo ist ein Buchungsdialog genau ein Task.

```mermaid
stateDiagram-v2
    state "Wartet auf Eingabe (INPUT_REQUIRED)" as W {
        state "Stadt oder Datum fehlt" as Q
        state "Terminliste liegt vor" as L
        state "Termin ist vorgemerkt" as B
        Q --> L: Angaben vollständig
        L --> B: Termin gewählt
        B --> L: „nein“ oder „Andere Praxis“
        B --> B: andere Zeit
    }
    state "Abgeschlossen (COMPLETED)" as C
    [*] --> Q: Nachricht, Angaben fehlen
    [*] --> L: Nachricht mit Stadt und Datum
    B --> C: „ja“ oder „Termin buchen“
    C --> [*]
```

- **Warten:** Solange der Dialog läuft, steht der Task nach jeder Antwort auf `TASK_STATE_INPUT_REQUIRED`. Der Orchestrator merkt sich die ID und schickt die nächste Nachricht an denselben Task.
- **Neustart:** Task und Dialogstand liegen in Postgres. Ein Dialog läuft deshalb nach einem Neustart des Fachagenten weiter.
- **Ende:** Mit der Buchung ist der Task abgeschlossen, das Ergebnis hängt als Artefakt daran. Die nächste Nachricht beginnt einen neuen Task.

Ausprobieren kann man das direkt am Fachagenten. `contextId` und `id` des Tasks stehen in der ersten Antwort:

```bash
bash scripts/a2a-curl-demo.sh dentist --message "Morgen Zahnarzt in Berlin"
```

```bash
bash scripts/a2a-curl-demo.sh dentist --conversation-id <contextId> --task-id <id> --message "1"
```

```bash
bash scripts/a2a-curl-demo.sh dentist --conversation-id <contextId> --task-id <id> --message "ja"
```

Den Dialog selbst beschreibt ein Graph in [SpecialistAgentService.kt](../specialist-agent-core/src/main/kotlin/com/rst/multiagent/specialist/SpecialistAgentService.kt), umgesetzt mit Spring AI Agent.

## Wenn der Host die Ansicht neu lädt

Claude Desktop lädt die App bei jedem Chatwechsel neu und gibt ihr dann wieder das *erste* Tool-Ergebnis. Ohne Gegenmaßnahme stünden nach einer Buchung wieder die freien Zeiten da.

Der Orchestrator speichert deshalb zu jeder Unterhaltung die letzte Oberfläche. Die App fragt sie bei jedem Laden mit `conversation_view` ab, auch das ein Tool nur für die App. Kommt keine Antwort, zeigt sie das Ergebnis des Hosts.

## Was der Agent bestimmt und was die App

| Suche beim Zahnarzt | Suche beim Augenarzt | Augenarzt, dunkel |
|---|---|---|
| ![Zahnarzttermine in Blaugrün mit Zahn-Icon](images/zahnarzt-suche-hell.png) | ![Augenarzttermine in Violett mit Auge-Icon](images/augenarzt-suche-hell.png) | ![Augenarzttermine in dunkler Darstellung](images/augenarzt-suche-dunkel.png) |

- **Der Agent** liefert Inhalt, Aufbau und Icon, dazu eine einzige Zahl für die Farbe: seinen Farbton.
- **Die App** leitet aus dem Farbton alle Akzentfarben ab. Hell oder dunkel übernimmt sie vom Host.

Der Farbton ist eine eigene Zusatzangabe dieser Demo (`portalAccentHue`) und gehört nicht zum Standard A2UI 1.0.

## Einen weiteren Fachagenten anbinden

Für einen Fachagenten nach demselben Muster, etwa einen Hautarzt, sind diese Schritte nötig. Sie sind aus dem Code abgeleitet und noch nicht mit einem dritten Agenten durchgespielt.

1. **Dienst anlegen:** ein Modul nach dem Vorbild von `dentist-agent-service`. Die Logik kommt aus `specialist-agent-core`, das Modul selbst enthält vor allem Startklasse, Konfiguration und Datenbankmigrationen.
2. **Fachgebiet beschreiben:** in der [`application.yml`](../dentist-agent-service/src/main/resources/application.yml) des neuen Dienstes unter `app.specialist`.
3. **Anbieter bereitstellen:** Sie müssen die MCP-Tools `search_<fachgebiet>_appointments` und `book_<fachgebiet>_appointment` anbieten.
4. **Adresse eintragen:** in der [`application.yml`](../orchestrator-service/src/main/resources/application.yml) des Orchestrators unter `app.orchestrator.agent-base-urls`.

Damit das Startskript den neuen Dienst mitstartet, muss er noch in `scripts/demo-stack.sh` stehen.

### Grenze: Agenten anderer Teams

Ein fremder Agent, der sich nur an A2A und A2UI hält, funktioniert hier noch nicht. Der Grund ist der Daten-Part `agent-reply` aus der Tabelle oben:

- **Text und Oberfläche** folgen offenen Standards, die jeder Agent kennen kann.
- **`agent-reply`** hat sich dieses Projekt selbst ausgedacht. A2A erlaubt zwar, Daten mitzuschicken, legt aber nicht fest, was darin steht. Bezeichnungen wie `SEARCH_RESULTS_READY` oder `BOOKED` kennt nur dieses Projekt.

Der Orchestrator liest aus diesem Part den Antworttext, die bekannten Angaben und ob schon gebucht ist. Fehlt er, bricht der Orchestrator mit einem Fehler ab, auch wenn Text und Oberfläche einwandfrei sind. Ein anderes Team müsste den Part also nachbauen. Seinen Aufbau zeigt `AgentReply` in [A2aModels.kt](../shared-kernel/src/main/kotlin/com/rst/multiagent/shared/A2aModels.kt).

Für das Aussehen gilt das nicht: Die Oberfläche darf ganz anders aufgebaut sein, solange sie den Basis-Katalog von A2UI nutzt.

## Lohnt sich das?

Für zwei ähnliche Agenten wie hier ginge es einfacher: Die Terminansicht wäre fest im Portal programmiert, und die Agenten schickten nur Daten. A2UI lohnt sich, sobald viele Agenten oder Agenten anderer Teams ihre eigenen Oberflächen mitbringen sollen, ohne dass jemand das Portal anpasst. Genau diesen Fall macht die Demo greifbar.

Erfahrungen mit den Hosts, Stolpersteine und Alternativen stehen in der [Bewertung von A2UI](a2ui-evaluation.md).
