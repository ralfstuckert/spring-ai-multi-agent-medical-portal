# Die Demo vorführen

Diese Anleitung führt durch eine Vorführung in Claude Desktop. Ein Patient bucht im Chat erst einen Zahnarzttermin per Klick und sucht dann einen Augenarzttermin. Der Augenarzt-Agent kommt dabei erst während des Chats dazu. Der Durchlauf dauert nur wenige Minuten. Was dabei technisch passiert, erklärt [A2A und A2UI](a2a-und-a2ui.md).

## Einmalig einrichten

**Voraussetzungen:** Docker, Java 25, Maven, Node (für `npx`), Claude Desktop und ein API-Key von OpenAI oder Anthropic.

Claude Desktop startet MCP-Server als lokale Programme, das Portal ist aber über HTTP erreichbar. Das kleine Programm `mcp-remote` verbindet beides. Ein öffentlicher Tunnel ist nicht nötig, alles bleibt auf dem eigenen Rechner. Nur die Sprachmodelle laufen bei ihren Anbietern.

1. Diese Datei öffnen:
   - macOS: `~/Library/Application Support/Claude/claude_desktop_config.json`
   - Windows: `%APPDATA%\Claude\claude_desktop_config.json`
2. Den Server eintragen. Stehen dort schon andere Server, nur den Block `medical-portal` ergänzen:

```json
{
  "mcpServers": {
    "medical-portal": {
      "command": "npx",
      "args": ["-y", "mcp-remote@0.19.0", "http://localhost:9080/mcp"]
    }
  }
}
```

## Vor der Vorführung

1. API-Key setzen (oder [Claude wählen](entwicklung.md#sprachmodell-wählen)) und den Stack starten:

   ```bash
   export OPENAI_API_KEY=<dein-key>
   ```

   ```bash
   bash scripts/demo-stack.sh start
   ```

   Der erste Start baut alles und dauert länger. Danach geht es mit `start --skip-build` schneller. Fertig ist er bei der Meldung „Der Stack ist bereit.“

2. Prüfen, ob alle Dienste bereit sind:

   ```bash
   bash scripts/demo-stack.sh status
   ```

3. Den Augenarzt-Agenten wieder stoppen, er kommt erst während der Vorführung dazu:

   ```bash
   bash scripts/demo-stack.sh stop ophthalmologist-agent
   ```

   Kürzer geht es ohne diesen Schritt, siehe [Ein Agent kommt dazu](#4-ein-agent-kommt-dazu).
4. **Erst jetzt** Claude Desktop starten. Lief es schon, ganz beenden und neu starten. Unter Einstellungen → Entwickler sollte `medical-portal` als „running“ erscheinen.
5. Ein Terminal bereithalten, in dem der API-Key und, falls gewählt, `MEDICAL_LLM` gesetzt sind.
6. Einen neuen Chat öffnen und die Seitenleiste einklappen, damit das Publikum keine anderen Chats sieht.

Am besten einmal ganz durchspielen: Beim ersten Mal fragt Claude Desktop womöglich, ob es die Tools des Portals benutzen darf.

## Der Ablauf

### 1. Zahnarzttermin suchen

Schreiben:

> Ich brauche morgen einen Zahnarzttermin in Berlin.

Nach einigen Sekunden erscheint die Terminansicht mit einer Karte je Praxis und ihren freien Zeiten.

<a href="images/claude-desktop-zahnarzt.png"><img src="images/claude-desktop-zahnarzt.png" width="520" alt="Claude Desktop mit der Frage und der Terminansicht des Zahnarzt-Agenten"></a>

**Dazu sagen:** Der Orchestrator hat den Zahnarzt-Agenten ausgewählt und ihn über A2A angesprochen. Die Ansicht stammt vom Zahnarzt-Agenten, nicht von Claude und nicht vom Portal.

Lange Ansichten kürzt Claude Desktop. „Mehr anzeigen“ blendet den Rest ein.

### 2. Zeit anklicken

Bei „Praxis Mitte Berlin“ auf **09:10** klicken. Dieselbe Ansicht zeigt jetzt den vorgemerkten Termin.

<a href="images/zahnarzt-vorgemerkt-hell.png"><img src="images/zahnarzt-vorgemerkt-hell.png" width="400" alt="Vorgemerkter Termin mit „Termin buchen“ und „Andere Praxis“"></a>

**Dazu sagen:** Der Klick ging direkt an den Zahnarzt-Agenten, ohne Sprachmodell. Deshalb schreibt Claude auch nichts dazu.

Wer mag, wechselt unter „Andere Zeiten“ die Uhrzeit oder geht mit „Andere Praxis“ zurück zur Liste.

### 3. Buchen

**Termin buchen** anklicken. Die Ansicht zeigt Praxis, Zeit, Adresse und Buchungsreferenz.

<a href="images/zahnarzt-gebucht-hell.png"><img src="images/zahnarzt-gebucht-hell.png" width="400" alt="Gebuchter Termin mit QR-Code"></a>

**Zum Mitmachen:** Der QR-Code enthält den Termin selbst. Wer ihn mit der Handykamera scannt, kann ihn in den Kalender übernehmen, ohne Verbindung zum Portal. Praxis und Adresse sind erfunden, den Eintrag also danach wieder löschen.

### 4. Ein Agent kommt dazu

Im selben Chat schreiben:

> Danke. Ich brauche außerdem einen Augenarzttermin in Berlin, auch morgen.

Das geht gerade nicht, das Portal bietet nur Zahnarzttermine an. Jetzt den Augenarzt-Agenten im Terminal starten und auf „ophthalmologist-agent ist bereit.“ warten:

```bash
bash scripts/demo-stack.sh start ophthalmologist-agent
```

Dann noch einmal fragen:

> Bitte frag das Portal noch einmal nach einem Augenarzttermin morgen in Berlin.

<a href="images/claude-desktop-zwei-fachgebiete.png"><img src="images/claude-desktop-zwei-fachgebiete.png" width="520" alt="Augenarzttermine in Violett, darunter nennt Claude die Zahnarztbuchung"></a>

**Dazu sagen:** Der Agent hat sich beim Start selbst bei der Registry angemeldet, der Orchestrator hat ihn dort gefunden. Am Portal wurde nichts geändert und nichts neu gestartet. Wer gerade angemeldet ist, zeigt <http://localhost:9083/.well-known/ai-catalog.json> im Browser. Produktiv käme davor eine Freigabe, denn ein angemeldeter Agent bekommt Nachrichten von Patienten. Mehr dazu unter [So wäre es produktiv](a2a-und-a2ui.md#so-wäre-es-produktiv).

Der neue Agent bringt sein eigenes Icon und seine eigene Farbe mit. Außerdem weiß Claude von der Zahnarztbuchung, obwohl sie per Klick zustande kam: Die Ansicht hat Claude den neuen Stand gemeldet.

Claude formuliert jedes Mal etwas anders. Ob es die Buchung von sich aus erwähnt, ist daher nicht sicher. Sonst einfach fragen: „Welchen Termin habe ich schon?“

**Kürzere Fassung:** Läuft der Augenarzt-Agent von Anfang an, erscheinen seine Termine gleich nach der ersten Frage. Die Registry lässt sich dann nur im Browser zeigen.

### 5. Aufräumen

```bash
bash scripts/demo-stack.sh stop
```

Die Daten in der Datenbank bleiben erhalten.

## Wenn mehr Zeit ist

- **Schreiben statt klicken:** Nach der Zahnarztsuche „11 Uhr“ schreiben, der Termin wird vorgemerkt. Bei „14 Uhr“ haben zwei Zahnarztpraxen frei, der Agent fragt nach, welche es sein soll. Beim Augenarzt passiert das bei „15 Uhr“.
- **Zusage mit Vorbehalt:** Ist ein Termin vorgemerkt, „Ja, aber geht es auch später?“ schreiben. Der Agent bucht nicht, sondern fragt nach.
- **Chat wechseln:** In einen anderen Chat gehen und zurückkommen. Die Ansicht zeigt weiterhin den letzten Stand, etwa die Buchung. Achtung: Dabei sind andere Chats zu sehen.
- **Hell und dunkel:** Die Darstellung in Claude Desktop umstellen, die Ansicht passt sich an.

## Wenn etwas hakt

| Beobachtung | Abhilfe |
|---|---|
| Claude kennt das Portal nicht | Läuft der Stack (`status`)? Danach Claude Desktop ganz beenden und neu starten. |
| Der Server lässt sich in Claude Desktop nicht starten | Findet es `npx` nicht, in der Konfiguration den vollen Pfad eintragen, etwa `/opt/homebrew/bin/npx`. |
| Nach einem Neustart des Stacks scheitern die Aufrufe | Auch Claude Desktop neu starten und einen neuen Chat beginnen. |
| Die Ansicht fehlt | Sie ist manchmal eingeklappt, ein Klick darauf öffnet sie. Fehlt sie ganz, hilft ein neuer Chat. |
| „Ich konnte deine Nachricht gerade nicht auswerten“ | Der Fachagent erreicht sein Sprachmodell nicht. API-Key des gewählten Anbieters und Internetverbindung prüfen, dann die Nachricht noch einmal schicken. |
| Das Portal bietet Zahnarzt- oder Augenarzttermine nicht an | Der Agent ist nicht angemeldet. `status` zeigt ihn dann als „startet“ oder „gestoppt“. Mit `start dentist-agent` oder `start ophthalmologist-agent` starten. |
| `start` bricht sofort ab | Die Meldung nennt den Grund, etwa einen fehlenden API-Key oder einen belegten Port. |

Die Logs der Dienste liegen in `.demo/`, das Log der Verbindung auf dem Mac unter `~/Library/Logs/Claude/mcp-server-medical-portal.log`.

## Andere Hosts

**MCPJam** ist ein Prüfwerkzeug für MCP-Server und zeigt Tools, Ansichten und die Nachrichten dahinter. Für eine Vorführung eignet es sich weniger.

```bash
npx -y @mcpjam/inspector@3.33.0
```

1. MCPJam öffnet sich im Browser. Sonst den ganzen Link aus der Ausgabe öffnen, denn er enthält ein Token für die Anmeldung.
2. Unter „Connect“ den Server `http://localhost:9080/mcp` verbinden.
3. Im „Playground“ den Ablauf durchspielen.

Zwei Eigenheiten von MCPJam 3.33.0: Das Modell erfährt nichts von Klicks und fragt danach womöglich erneut nach einer Auswahl. Außerdem spielt MCPJam jede Nachricht in mehreren nachgeahmten Hosts gleichzeitig ab.

**ChatGPT** ist nicht geprüft. Es erreicht nur öffentliche HTTPS-Adressen, der lokale Stack bräuchte dafür einen Tunnel.
