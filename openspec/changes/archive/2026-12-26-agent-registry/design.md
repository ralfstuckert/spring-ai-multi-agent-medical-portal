# Design

## Context

Den Anlass nennt proposal.md. `HttpA2aAgentClient` lädt heute bei jeder Nachricht die Agent-Cards von den URLs aus `agent-base-urls` und gibt sie dem Sprachmodell zur Auswahl. Bekannte Agenten dürfen also schon kommen und gehen, unbekannte findet er nicht. Antwortet kein Agent, wirft der Router eine Ausnahme.

Das Schwesterprojekt `spring-ai-a2a` (Kreuzfahrt-Portal), aus diesem hier abgeleitet, hat am 26.12.2026 eine Registry bekommen. Sein `A2aAgentClient` glich davor bis auf die Paketnamen dem hiesigen, A2A Java SDK (1.4.0) und Spring AI Agent (0.8.1) sind dieselben. Dieser Change übernimmt die Lösung und passt sie an. Beide Bibliotheken enthalten selbst keine Registry.

Stand der offenen Vorlagen laut dem Design dort:

| Vorlage | Regelt | Stand |
|---|---|---|
| [AI Catalog](https://ai-catalog.io/) | Verzeichnis unter `/.well-known/ai-catalog.json` | 0.9, Release Candidate; im [Entwicklungszweig von A2A 1.1](https://github.com/a2aproject/A2A/blob/dev-1.1/docs/topics/agent-discovery.md) der bevorzugte Weg |
| [a2a-registry-server](https://github.com/a2a-lib/a2a-registry-server) 0.3.0 | Anmelden, Lebenszeichen, Abmelden über REST | junges Einzelprojekt, kein Standard |

## Goals / Non-Goals

**Goals:**
- Das Muster eines produktiven Systems zeigen: anmelden, finden, über A2A ansprechen, Ausfälle überstehen.
- Eine Registry, die man in wenigen Minuten versteht: ohne Datenbank, ohne Sprachmodell, ohne neue Bibliothek.
- Die einzelnen Fachagenten enthalten keinen Code zur Anmeldung, er steckt in `specialist-agent-core`.

**Non-Goals:**
- Eine Registry, die selbst produktiv taugt. Die Unterschiede stehen in der Doku.
- Vollständige Übereinstimmung mit `a2a-registry-server`.
- Gemeinsamer Code mit dem Schwesterprojekt. Beide Demos bleiben unabhängig.

## Decisions

**Eine eigene Registry als Modul `agent-registry-service` auf Port 9083.** Sie hält die Anmeldungen im Arbeitsspeicher. Nach einem Neustart melden sich die Agenten selbst wieder an.
- Verworfen: Eureka oder Consul. Sie kennen Dienste, aber keine Agent-Cards.
- Verworfen: Nacos. Es kennt Agent-Cards, ist aber ein eigenes Produkt mit weit größerem Umfang.
- Verworfen: das Verzeichnis im Orchestrator. Dann müssten die Agenten ihn kennen, und in der Demo wäre die Registry nicht zu sehen.

**Zum Finden AI Catalog, zum Anmelden ein Ausschnitt der API von `a2a-registry-server`.** Fürs Anmelden gibt es keinen Standard.

```http
POST /v1/agents
{ "id": "dentist-agent-service", "ttlSeconds": 15, "agentCard": { … } }

201 Created
{ "status": "registered", "leaseToken": "…", "expiresAt": "…" }
```

```http
GET /.well-known/ai-catalog.json
{
  "specVersion": "0.9",
  "entries": [
    {
      "identifier": "urn:air:medical-portal.example:dentist-agent-service",
      "type": "application/a2a-agent-card+json",
      "data": { … die Agent-Card … }
    }
  ]
}
```

Lebenszeichen (`POST /v1/agents/{id}/heartbeat`) und Abmeldung (`DELETE /v1/agents/{id}`) tragen das Token im Header `X-Registry-Lease-Token`. Fehler kommen als Problem Details (RFC 9457). Die Kennung nutzt eine für Beispiele reservierte Domain, denn das Portal ist erfunden.

**Eine ID hat genau eine Anmeldung, die letzte gilt.** Die ID ist der Name aus der Agent-Card, nach dem der Orchestrator auch leitet. So ersetzt ein neu gestarteter Agent nach einem Absturz seine alte Anmeldung.

**Die Agent-Card steht vollständig im Katalog.** Der Orchestrator braucht so nur einen Aufruf. Die Registry hält die Card als allgemeine Map, damit unbekannte Felder erhalten bleiben, und prüft nur Name und Adresse.
- Verworfen: ein Verweis auf die Card beim Agenten. Dafür bräuchte jede Nachricht wieder einen Aufruf je Agent.

**Gültigkeit 15 Sekunden, Lebenszeichen alle 5 Sekunden**, beides einstellbar. Zwei verlorene Lebenszeichen schaden nicht. Abgelaufene Anmeldungen filtert die Registry beim Lesen. Die Zeit kommt aus einer `Clock`, damit Tests nicht warten.

**Die Anmeldung ist eine Klasse `AgentRegistrar` in `specialist-agent-core`.** Sie nimmt die Card aus dem vorhandenen `AdvertisedAgent` und beginnt, sobald der Webserver Anfragen annimmt. Auf 401 und 404 folgt sofort eine neue Anmeldung. Aufrufe haben 2 Sekunden Zeitlimit, damit das Beenden nicht hängt. Ohne `app.specialist.registry-url` meldet sich der Agent nicht an, die bestehenden Tests der Fachagenten bleiben so unverändert.

**Der Orchestrator fragt über ein kleines Interface `AgentRegistry`.** `HttpA2aAgentClient` nutzt es statt der URL-Liste. Die Implementierung liest den Katalog bei jeder Nachricht und überspringt andere Typen, unlesbare Cards und Agenten ohne A2A über HTTP+JSON. Ist die Registry nicht erreichbar, liefert sie den letzten gelesenen Stand. Ein leerer Katalog ist dagegen eine gültige Antwort.

**Der Router-Prompt bekommt eine neue Regel für Anliegen ohne passenden Agenten.** Heute verlangt er nur eine Rückfrage. Solange der Augenarzt-Agent fehlt, soll das Portal stattdessen sagen, dass das gerade nicht geht, und nennen, wobei es laut den Agent-Cards helfen kann. Eine Rückfrage bleibt für unklare Anliegen.

**Ohne Agenten antwortet der Orchestrator selbst, ohne Sprachmodell.** Er behandelt das wie eine Rückfrage: Die Nachrichten kommen in den Verlauf, der begonnene Dialog bleibt.

**Lesen und Schreiben der Agent-Card als JSON liegt in `shared-kernel`** und nutzt die Protobuf-Abbildung des SDK. Jackson würde die Typen des SDK nicht nach dem A2A-Schema schreiben.

**Die Registry lauscht nur auf `127.0.0.1`.** Wer sich anmelden kann, bekommt Nachrichten der Patienten.

**`demo-stack.sh` startet die Registry zuerst** und meldet „bereit“ erst, wenn beide Fachagenten im Katalog stehen. Im Skript heißt ein Agent `dentist-agent`, in Card und Katalog `dentist-agent-service`. Die Prüfung nutzt deshalb die Spalte mit dem Modulnamen, der dem Namen in der Card gleicht. `start <dienst>` und `stop <dienst>` steuern einen einzelnen Dienst mit dem vorhandenen JAR.

**Der Smoke-Test startet die Registry selbst**, wie alle anderen Dienste. Er prüft zusätzlich, dass der Augenarzt-Agent während einer Unterhaltung dazukommt.

**Die Vorführung lässt den Augenarzt-Agenten beim Wechsel des Fachgebiets dazukommen.** Er wird vor dem Chat gestoppt. Der erste Wunsch nach einem Augenarzttermin geht nicht, dann startet man den Agenten und fragt erneut. Der Ablauf ohne Stoppen bleibt als kürzere Fassung möglich.

**Ein Abschnitt „So wäre es produktiv“ in `docs/a2a-und-a2ui.md`** stellt Demo und produktives System gegenüber:

| Thema | Demo | Produktiv |
|---|---|---|
| Vertrauen | Jeder lokale Prozess darf sich anmelden | Anmeldung nur mit Dienstidentität und Freigabe, möglichst signierte Agent-Cards |
| Betrieb der Registry | Eine Instanz, Daten im Arbeitsspeicher | Mehrere Instanzen, dauerhafte Speicherung |
| Instanzen eines Agenten | Eine je Name | Mehrere hinter einer stabilen Adresse |
| Lebenszeichen | Der Agent meldet sich selbst | Auf Kubernetes prüft meist die Plattform die Instanzen, die Registry führt die freigegebenen Agenten |

Der Abschnitt nennt auch den Grund für die Freigabe: Ein angemeldeter Agent bekommt Nachrichten von Patienten, und seine Beschreibung landet im Prompt des Routers.

## Risks / Trade-offs

- [Ein abgestürzter Agent steht noch bis zu 15 Sekunden im Katalog, eine Nachricht an ihn scheitert; heute fehlt er sofort] → Für die Demo hingenommen. Regulär beendete Agenten melden sich sofort ab.
- [Das Sprachmodell könnte nach „das geht gerade nicht“ auch dann ablehnen, wenn der Agent inzwischen da ist] → Der Smoke-Test prüft genau diesen Ablauf mit beiden Anbietern. Reicht der Prompt nicht, bekommt er eine Regel, dass nur die aktuellen Agent-Cards zählen.
- [Claude Desktop könnte nach der Absage das Portal nicht noch einmal fragen] → Den Ablauf vor der Doku im echten Host durchspielen.
- [Der geänderte Prompt könnte Rückfragen bei unklaren Anliegen verdrängen] → Der Smoke-Test prüft auch ein unklares Anliegen.
- [Zwei Agenten mit demselben Namen verdrängen sich abwechselnd] → Die Registry schreibt jede Ersetzung ins Log.
- [AI Catalog ist noch nicht final] → Das Format steckt an genau einer Stelle je Seite.

## Migration Plan

`agent-base-urls` entfällt ersatzlos. Wer das Startskript nutzt, muss nichts tun. Wer Dienste einzeln startet, startet zusätzlich `agent-registry-service`. Gespeicherte Unterhaltungen bleiben gültig, denn die Namen der Agenten ändern sich nicht.
