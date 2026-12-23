# Bewertung von A2UI

Lohnt es sich, dass Agenten ihre Oberfläche selbst mitbringen? Dieses Dokument hält fest, was wir beim Bau der Demo gelernt haben. Wie die Teile zusammenspielen, erklärt [A2A und A2UI](a2a-und-a2ui.md).

Stand: 23.12.2026. Geprüft mit A2UI 1.0, `@a2ui/lit` 0.17.1, `@a2ui/web_core` 0.18.0, `@modelcontextprotocol/ext-apps` 2.2.0, MCPJam 3.33.0 und Claude Desktop 19.56994.0 über `mcp-remote` 0.19.0.

## Ergebnis

**A2UI funktioniert, aber über einen Umweg.** Die geprüften Hosts zeichnen A2UI nicht selbst. Deshalb liefert der Orchestrator eine MCP App mit, also eine HTML-Seite, die der Host im Chat anzeigt und die A2UI zeichnet. In Claude Desktop gelingt der ganze Ablauf: suchen, per Klick buchen, und das Modell kennt danach die Buchung.

**Empfehlung:**

| Situation | Vorschlag |
|---|---|
| Wenige, ähnliche Agenten wie in dieser Demo | MCP App ohne A2UI, das ist einfacher |
| Viele Agenten oder Agenten anderer Teams mit eigenen Oberflächen | A2UI |
| Host kann keine MCP Apps | Nur Text, das kann das Portal weiterhin |

Vor einem Einsatz mit ChatGPT müsste man dort zuerst prüfen, ob die App die Oberfläche bekommt und das Modell von Klicks erfährt.

## Was für A2UI spricht

**Der Agent kann seine Ansicht allein erweitern.** Der QR-Code nach der Buchung kam nur durch eine Änderung am Fachagenten dazu. Portal und App blieben unverändert.

**Die App kennt keine Fachgebiete.** Zahn und Auge, Blaugrün und Violett kommen aus der Konfiguration der Agenten.

**Der Agent schickt keinen Code.** Er beschreibt nur Bausteine aus einem festen Katalog. Er kann also kein eigenes Skript in den Chat bringen.

## Was dagegen spricht

**Mehr Teile.** Für A2UI und die App kamen rund 530 Zeilen Kotlin, 260 Zeilen Web-Code und 80 Zeilen Build-Konfiguration dazu, ohne Tests und kleinere Anpassungen an bestehendem Code. Der Maven-Build lädt zusätzlich Node und npm-Pakete.

**Große App.** Sie ist 794 kB groß, komprimiert 205 kB. Für eine Terminliste ist das viel, für einen allgemeinen Zeichner vertretbar.

**Junge Bausteine.** Die Pakete `@a2ui/*` liegen noch unter Version 1.0 und ändern sich schnell. Für Java und Kotlin haben wir kein SDK gefunden, die Agenten bauen die Nachrichten deshalb selbst zusammen.

## Was das Modell sieht und was nur die App

Diese Trennung war die wichtigste Erkenntnis. Ein Tool-Ergebnis hat zwei Bereiche:

- **`content`** liest das Sprachmodell. Eine Kennzeichnung „nur für den Nutzer“ (`audience: ["user"]`) änderte daran in keinem geprüften Host etwas.
- **`_meta`** geht an die App und nicht ans Modell.

Zuerst lag die Oberfläche als eingebettete Ressource im `content`. Claude Desktop gab sie dem Modell, die App bekam nur einen Platzhalter. Seitdem liegt sie in `_meta["org.a2ui/ui"].messages`.

**Das Modell soll die Termine nicht nacherzählen.** Mit allen Terminen im Text schrieb Claude sie zusätzlich als Tabelle in den Chat, und die erste Ansicht erschien erst nach über 30 Sekunden. Ein Hinweis auf die Ansicht genügte nicht. Heute bekommt das Modell nur die erste Zeile der Antwort und einen Hinweis. Auch der Verlauf aus `get_conversation_state` ist gekürzt, denn darüber holte sich das Modell die Liste sonst vermutlich doch.

**Das Modell soll nichts erfinden.** Ein kleineres Modell in MCPJam schickte eine selbst formulierte Nachricht mit einer Zahl darin, und der Agent merkte prompt diesen Termin vor. Die Beschreibung des Tools verlangt seitdem die Nachricht des Patienten im Wortlaut.

Umfang je Schritt beim Zahnarzt, gemessen in Zeichen:

| Schritt | Text fürs Modell, ohne Ansicht | Text fürs Modell, mit Ansicht | A2UI, nur für die App |
|---|---:|---:|---:|
| 13 Termine gefunden | 1.087 | 534 | 7.839 |
| Termin vorgemerkt | 660 | 759 | 3.293 |
| Gebucht, mit QR-Code | 681 | 781 | 18.342 |

Läge die Oberfläche im `content`, müsste das Modell diese Mengen bei jedem Schritt mitlesen.

## Wie das Modell von Klicks erfährt

Wir haben drei Wege ausprobiert:

| Weg | Ergebnis |
|---|---|
| Klick direkt an den Agenten, ohne Meldung | Schnell, aber das Modell weiß nichts von der Buchung |
| Klick als Nachricht des Patienten (`ui/message`) | Das Modell weiß alles, aber jeder Klick dauert 10 bis 15 Sekunden und hängt eine neue Ansicht an den Chat |
| **Klick direkt an den Agenten, danach Meldung an den Host** (`ui/update-model-context`) | Schnell, dieselbe Ansicht ändert sich, das Modell erfährt es mit der nächsten Nachricht |

Der dritte Weg ist im Einsatz. Er setzt voraus, dass der Host die Meldung weitergibt. MCPJam sagt das zu, verwirft sie aber. Die App kann das nicht erkennen und deshalb auch nicht ausweichen.

## Verhalten der Hosts

| | Claude Desktop | MCPJam 3.33.0 | ChatGPT |
|---|---|---|---|
| `_meta` geht an die App | ja | ja | laut Entwicklerberichten nein |
| `_meta` geht ans Modell | nein | nein | ungeprüft |
| Buchen per Klick in einer Ansicht | ja | ja | ungeprüft |
| Meldung nach dem Klick geht ans Modell | ja | nein | laut Entwicklerberichten nein (Web) |

**Claude Desktop**
- Es lädt die App bei jedem Chatwechsel neu und gibt ihr wieder das erste Ergebnis. Den Speicher für Ansichten aus dem MCP-Apps-SDK bietet es nicht an. Deshalb merkt sich das Portal die letzte Oberfläche.
- Manchmal erscheint die Ansicht eingeklappt und lädt erst beim Aufklappen. Warum, wissen wir nicht.
- Nach einem Neustart erschien in einem alten Chat einmal gar keine Ansicht mehr, in einem neuen Chat dann wieder.

**MCPJam**
- Es spielt jede Nachricht in mehreren nachgeahmten Hosts zugleich ab.
- Ein Klick direkt nach dem Erscheinen der Ansicht kann danebengehen, weil der Chat noch scrollt.

## Stolpersteine beim Zeichnen

- **Überschriften:** A2UI sieht dafür Markdown vor, der Lit-Renderer zeigt es ohne Übersetzer aber wörtlich an. Die App bringt einen kleinen mit. Er kennt nur Überschriften und maskiert HTML.
- **Icons:** Die benannten Icons brauchen eine Schriftart, die die App nicht nachladen darf. Ein eigener SVG-Pfad funktioniert.
- **Farben:** A2UI 1.0 hat kein Feld dafür. Die Agenten schicken ihren Farbton als Zusatzangabe, die App leitet daraus mit `oklch()` lesbare Farben ab. Andere Zeichner ignorieren die Angabe.
- **Hell und dunkel:** Vite ersetzte die CSS-Funktion `light-dark()` durch eine Abfrage des Betriebssystems, die Farben folgten dann nicht mehr dem Host. Ein passendes `cssTarget` verhindert das.
- **Sicherheitsregeln der Hosts:** Hosts verbieten in der App `eval`. Die Bibliothek zod probiert es trotzdem aus und löst Warnungen aus. Die Einstellung `jitless` beseitigt sie.
- **Ankündigung im Agenten:** Der A2A-Server von Spring AI Agent reicht die Metadaten einer Nachricht nicht an den Dialog weiter. Eine kleine Klasse davor (`A2uiAgentExecutor`) übernimmt das.

## Termin in den Kalender

| Weg | Ergebnis in Claude Desktop |
|---|---|
| Datei über den Host herunterladen (`ui/download-file`) | abgelehnt, ohne Begründung |
| Datei über einen Link in der App herunterladen | keine Datei angekommen |
| **QR-Code mit dem Termin** | Das Handy bietet den Termin für den Kalender an |

Der Fachagent erzeugt den QR-Code als Bild. Zwei Dinge waren dabei zu beachten: Die Zeit steht ohne Zeitzone im Code, denn in UTC trug das Handy den Termin eine Stunde zu früh ein. Und der Ort verzichtet auf Zeichen, die im Kalenderformat maskiert werden müssten, weil das Handy die Maskierung mit anzeigte. Geprüft haben wir das mit einem Handy.

## Alternativen

- **MCP App ohne A2UI:** Die Agenten schicken nur Daten, die App hat die Terminansicht fest eingebaut. Das spart das zusätzliche Format und viel Code. Dafür braucht jede neue Art von Agent eine Änderung an der App.
- **Nur Text:** Das funktioniert in jedem Host, ist aber umständlicher als ein Klick.
- **A2UI direkt im Host:** Das wäre die schönste Lösung, denn dann fielen die App und ihr Build weg. Dafür müssten Hosts A2UI selbst zeichnen.
