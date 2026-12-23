# Medical Services Portal Architecture Plan

Dieses Dokument beschreibt das neue Zielbild zusätzlich zu den bestehenden Architekturplänen. Die bisherigen Dokumente [multi-agent-architecture-plan.md](multi-agent-architecture-plan.md) und [multi-agent-architecture-actual-plan.md](multi-agent-architecture-actual-plan.md) bleiben unverändert als historische beziehungsweise aktuelle Referenz erhalten.

## Zielbild

- `orchestrator-service` bleibt der einzige produktive Einstieg, wird fachlich aber zu einem medizinischen Service-Portal.
- Statt `travel-agent-service` und `medical-agent-service` gibt es im Zielbild genau zwei Fachagenten:
  - `dentist-agent-service` für Zahnarzttermine
  - `ophthalmologist-agent-service` für Augenarzttermine
- Jeder Fachagent bindet genau zwei provider-spezifische MCP-Server an.
- Jeder MCP-Server repräsentiert genau eine Praxis beziehungsweise einen Leistungserbringer.
- Die Fachagenten aggregieren Suchergebnisse ihrer beiden Provider, präsentieren eine gemeinsame Auswahlliste und buchen anschließend gezielt beim gewählten Provider.
- Der Orchestrator spricht die Fachagenten weiterhin ausschließlich über A2A an.
- REST, SSE und MCP bleiben produktiv nur am Orchestrator exponiert.

## Architektur

```mermaid
flowchart LR
    Patient["Patient"]

    subgraph Host["MCP-Host: Claude Desktop / MCPJam / ChatGPT"]
        HostLLM["Sprachmodell des Hosts"]
        App["MCP App ui://medical-portal/appointment<br/>A2UI-Renderer im iframe"]
    end

    Patient -->|Chat| HostLLM
    Patient -->|Klick| App
    App -.->|"ui/update-model-context"| HostLLM
    HostLLM <-->|"MCP conversation_step"| Portal
    Portal -->|"A2UI in _meta org.a2ui/ui"| App
    App <-->|"MCP conversation_action<br/>nur für die App"| Portal
    Patient -.->|REST / SSE| Portal

    Portal["orchestrator-service<br/>Medical services portal<br/>Spring AI + OpenAI<br/>REST / SSE / MCP<br/>A2A client"]

    Portal -->|"A2A HTTP+JSON<br/>mit A2UI-Erweiterung"| DentistAgent["dentist-agent-service<br/>A2A server, A2UI-Oberflächen<br/>provider aggregation"]
    Portal -->|"A2A HTTP+JSON<br/>mit A2UI-Erweiterung"| OphAgent["ophthalmologist-agent-service<br/>A2A server, A2UI-Oberflächen<br/>provider aggregation"]

    subgraph Dentists["Dentist providers"]
        DentistAgent -->|MCP| DentistA["dentist-provider-a-mcp-mock"]
        DentistAgent -->|MCP| DentistB["dentist-provider-b-mcp-mock"]
    end

    subgraph Ophthalmologists["Ophthalmologist providers"]
        OphAgent -->|MCP| OphA["ophthalmologist-provider-a-mcp-mock"]
        OphAgent -->|MCP| OphB["ophthalmologist-provider-b-mcp-mock"]
    end

    Playground["A2A Playground<br/>CLI / Web Dev Tool"] --> DentistAgent
    Playground --> OphAgent

    Portal --> PgOrch[("Postgres schema orchestrator")]
    DentistAgent --> PgDent[("Postgres schema dentist")]
    OphAgent --> PgOph[("Postgres schema ophthalmologist")]
```

Die editierbare Mermaid-Quelle liegt zusätzlich in [medical-portal-architecture.mmd](medical-portal-architecture.mmd).

## Oberflächen mit A2UI

Die Fachagenten beschreiben jeden Schritt des Dialogs zusätzlich als A2UI-1.0-Oberfläche im Basis-Katalog: eine Karte je Praxis mit ihren freien Zeiten als Schaltflächen, den vorgemerkten Termin mit den anderen Zeiten der Praxis, „Termin buchen“ und „Andere Praxis“, die Buchung mit Referenz. Sie senden die Oberfläche nur, wenn der Aufrufer in seiner A2A-Nachricht ankündigt, dass er A2UI darstellen kann.

- Der Orchestrator kündigt A2UI nur an, wenn der MCP-Client MCP Apps unterstützt. Er legt die Oberfläche in `_meta["org.a2ui/ui"].messages` des Ergebnisses von `conversation_step`. Hosts geben `_meta` an die App und nicht ans Modell; das Modell bekommt nur die erste Zeile der Agentenantwort und einen Verweis auf die Ansicht.
- Die MCP App `ui://medical-portal/appointment` stellt die Oberfläche im Host dar. Sie kennt weder Fachgebiete noch Dialog.
- Ein Klick geht per Tool `conversation_action`, das nur die App sieht, an den Orchestrator. Er leitet ihn ohne erneutes Routing als A2UI-Aktion über A2A an den zugewiesenen Agenten. Der Agent behandelt sie wie die entsprechende Texteingabe, die App zeigt die Antwort in derselben Ansicht.
- Danach meldet die App den Antworttext des Agenten per `ui/update-model-context`. Hosts, die das ans Modell weitergeben, halten so das Modell auf dem Stand, ohne eine Modellrunde je Klick.
- Der Orchestrator speichert die letzte Oberfläche je Unterhaltung. Lädt der Host die App neu, holt sie den Stand mit `conversation_view`, das ebenfalls nur sie sieht. Nach der Buchung beantwortet der Orchestrator Klicks mit der Buchung, ohne den Agenten zu fragen.

Bewertung und Messungen: [a2ui-evaluation.md](a2ui-evaluation.md).

## Fachliche Verantwortung

### Orchestrator

- Führt den Patientendialog über REST, SSE oder MCP.
- Erkennt, ob es um Zahnarzt oder Augenarzt geht.
- Delegiert pro Turn an genau einen Fachagenten oder stellt selbst eine Rückfrage, wenn die Spezialisierung noch unklar ist.
- Verwendet weiterhin A2A-Agent-Cards als Discovery- und Routing-Grundlage.
- Hält den globalen Conversation-State in `orchestrator`.

### Dentist-Agent

- Besitzt den kompletten Flow für Zahnarzttermine.
- Sammelt die notwendigen Suchparameter wie Stadt, Datum und optional Versicherungs- oder Präferenzangaben.
- Fragt beide Zahnarzt-Provider per MCP ab.
- Normalisiert die Antworten in eine gemeinsame interne Ergebnisliste.
- Kennzeichnet jede Option eindeutig mit `providerId` und `providerName`.
- Führt die Buchung ausschließlich beim Provider der gewählten Option aus.

### Ophthalmologist-Agent

- Besitzt den kompletten Flow für Augenarzttermine.
- Nutzt denselben Interaktionsrahmen wie der Dentist-Agent, aber mit eigener Fachsprache und eigenen Provider-MCP-Backends.
- Aggregiert zwei Augenarzt-Provider und bucht anschließend gezielt beim gewählten Provider.

### Provider-MCP-Server

- Jeder Provider-Mock steht für genau eine Praxis.
- Die Provider-Mocks bleiben deterministisch und stateless oder leichtgewichtig zustandsbehaftet, damit lokale Tests reproduzierbar bleiben.
- Alle Provider eines Fachbereichs teilen sich denselben Tool-Vertrag, damit der jeweilige Fachagent beide Server gleich behandeln kann.

## Zielmodule

- Bleiben bestehen:
  - `shared-kernel`
  - `orchestrator-service`
  - `a2a-playground`
- Werden ersetzt oder aufgeteilt:
  - `medical-agent-service` wird aufgespalten in `dentist-agent-service` und `ophthalmologist-agent-service`
  - `dentist-mcp-mock` wird in zwei provider-spezifische Zahnarzt-Mocks aufgeteilt
  - `eye-mcp-mock` wird in zwei provider-spezifische Augenarzt-Mocks aufgeteilt
- Werden aus dem Zielbild entfernt:
  - `travel-agent-service`
  - `flight-mcp-mock`
  - `train-mcp-mock`

Für die Migration kann das Travel-Setup vorübergehend im Monorepo verbleiben. Im Zielzustand darf es aber weder im Standard-Smoke-Test noch in `app.orchestrator.agent-base-urls` eine Rolle spielen.

## Öffentliche Schnittstellen

### Orchestrator

- `POST /api/conversations`
- `POST /api/conversations/{conversationId}/messages`
- `GET /api/conversations/{conversationId}/events`
- MCP unter `/mcp`
- Die MCP-Server-Instruktionen und MCP-Tool-Beschreibungen positionieren den Einstieg als medizinisches Service-Portal.
- Diese Texte benennen bewusst keine feste Liste aktueller Fachgebiete oder Business-Agenten.
- Fachliche Details zu heute verfügbaren Spezialisierungen gehören in nachgelagerte Routing- und Agent-Logik, nicht in die stabile Portalbeschreibung.

### Fachagenten

- `GET /.well-known/agent-card.json`
- `GET /v1/card`
- `POST /v1/message:send`

### Provider-MCP-Server

- Zahnarzt-Provider:
  - `search_dentist_appointments`
  - `book_dentist_appointment`
- Augenarzt-Provider:
  - `search_ophthalmologist_appointments`
  - `book_ophthalmologist_appointment`

Falls eine sanfte Migration wichtiger ist als perfekte Benennung, kann der Augenarzt-Vertrag zunächst noch die bestehenden `eye_*`-Toolnamen behalten. Das Zielbild verwendet aber bewusst `ophthalmologist_*`, damit Service-, Agent- und Toolsprache konsistent bleiben.

## Portal-Wording am MCP-Rand

- Der MCP-Rand des Orchestrators beschreibt sich generisch als Zugang zu medizinischen Services, Terminfindung und Terminabwicklung.
- Er vermeidet Formulierungen wie "für Zahnarzt und Augenarzt", weil diese Liste mit zusätzlichen Fachagenten veralten würde.
- Tool-Beschreibungen bleiben auf Portalaktionen fokussiert, zum Beispiel:
  - Gespräch starten oder fortsetzen
  - Gesprächsstatus lesen
  - Gespräch abbrechen
- Die jeweils konkret unterstützte Fachdomäne wird erst zur Laufzeit über Routing, Agent-Cards und Downstream-Agenten bestimmt.
- Dadurch bleibt die MCP-Vertragsoberfläche stabil, auch wenn später weitere Fachagenten wie Dermatologie oder Orthopädie hinzukommen.

## Daten- und Vertragsdeltas

Das aktuelle gemeinsame Modell reicht für ein einzelnes Backend pro Fachgebiet aus, nicht aber sauber für Provider-Aggregation. Für das Zielbild werden folgende Deltas empfohlen:

- `RecommendationOption` erhält zusätzliche Metadaten:
  - `providerId`
  - `providerName`
  - optional `specialty`
  - optional `practiceId`: Termine desselben Anbieters mit derselben Kennung sind Zeiten einer Praxis
- `BookingConfirmation` enthält zusätzlich:
  - `providerId`
  - `providerName`
- `WorkflowState.context` und `KnownFact` führen mindestens:
  - `specialty`
  - `providerId`
  - `providerName`
  - `appointmentDate`
  - `city`
- Die Fachagenten speichern die letzte aggregierte Ergebnisliste inklusive Provider-Zuordnung, damit spätere Auswahl und Buchung deterministisch bleiben.

Wenn Rückwärtskompatibilität während der Umstellung wichtig ist, sollten neue Felder im Shared Kernel zunächst optional mit Defaults eingeführt werden.

## Ablauf pro Fachagent

1. Der Patient beschreibt seinen Terminwunsch beim Orchestrator.
2. Der Orchestrator routet an `dentist-agent-service` oder `ophthalmologist-agent-service`.
3. Der Fachagent sammelt fehlende Parameter.
4. Der Fachagent fragt beide Provider seines Fachgebiets an, idealerweise parallel.
5. Der Fachagent normalisiert und merged die Treffer in eine Liste.
6. Die Antwort an den Patienten zeigt Termin, Praxisname und Provider-Kennung pro Option.
7. Nach Auswahl und Bestätigung ruft der Fachagent genau den Buchungstool-Aufruf des gewählten Providers auf.
8. Der Fachagent gibt eine A2A-Antwort mit Buchungsreferenz und Provider-Fakten an den Orchestrator zurück.

## Teststrategie

- Unit-Tests für:
  - Routing zwischen Zahnarzt und Augenarzt
  - Provider-Merge- und Sortierlogik
  - Auswahl- und Bestätigungslogik pro Fachagent
- A2A-Contract-Tests für:
  - `dentist-agent-service`
  - `ophthalmologist-agent-service`
- MCP-Integrationstests für alle vier Provider-Mocks.
- Agent-Integrationstests je Fachagent gegen beide eigenen Provider-MCP-Server.
- End-to-End-Tests über den Orchestrator für:
  - Zahnarzt-Flow
  - Augenarzt-Flow
  - Rückfrage bei fehlender Spezialisierung
  - Restart mit persistiertem Gesprächszustand
- Manuelle Direkt-Tests über `a2a-playground` gegen beide Fachagenten.

## Migrationsplan vom aktuellen Stand

### Phase 1: Orchestrator fachlich neu ausrichten

- System Prompt, MCP-Instruktionen und Service-Beschreibung auf medizinisches Portal umstellen.
- MCP-Tool-Beschreibungen auf generische Portal-Sprache umstellen und feste Service-Listen vermeiden.
- `agent-base-urls` auf die zwei neuen Fachagenten reduzieren.
- Routing-Tests von Travel/Medical auf Dentist/Ophthalmologist umschreiben.

### Phase 2: Medical-Agent aufspalten

- Gemeinsame Terminlogik aus `medical-agent-service` extrahieren, soweit sie von beiden Fachagenten wiederverwendet werden soll.
- `dentist-agent-service` aus dem heutigen Zahnarzt-Zweig des Medical-Agents ableiten.
- `ophthalmologist-agent-service` aus dem heutigen Augenarzt-Zweig des Medical-Agents ableiten.
- Fachspezifische Session-Repositories und Agent-Cards separat führen.

### Phase 3: Provider-Mocks vervielfachen

- Den bisherigen Zahnarzt-Mock in zwei Provider-Mocks überführen.
- Den bisherigen Augenarzt-Mock in zwei Provider-Mocks überführen.
- Pro Provider eindeutige Praxisnamen, Zeitslots und Buchungsreferenzen definieren.
- Die Fachagenten so umbauen, dass sie pro Specialty zwei MCP-Clients verwalten und Ergebnisse aggregieren.

### Phase 4: Shared-Kernel und Tests nachziehen

- Shared Models für Provider-Metadaten erweitern.
- Smoke-Test, Demo-Skripte und Contract-Tests auf das neue Service- und Portmodell umstellen.
- Travel-Module aus Standarddokumentation und Standardtestpfaden entfernen.

## Abgrenzung zum aktuellen Ist-Zustand

- Heute gibt es im Repo noch `travel-agent-service` und einen zusammengefassten `medical-agent-service`.
- Heute hat Medical genau ein Zahnarzt- und ein Augenarzt-MCP-Backend.
- Heute kennt der Medical-Agent keine echte Provider-Aggregation innerhalb derselben Spezialisierung.
- Dieses Dokument definiert daher eine echte fachliche Umstrukturierung und nicht nur ein Umbenennen bestehender Services.
