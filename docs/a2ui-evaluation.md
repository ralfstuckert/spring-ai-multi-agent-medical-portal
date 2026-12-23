# Bewertung: A2UI im Medical Services Portal

Stand: 22.12.2026, Phase 5 (`evaluate-a2ui`), Klickweg überarbeitet in Phase 6 (`prepare-demo`) und Phase 7 (`update-surfaces-in-place`). Geprüft mit A2UI 1.0, `@a2ui/lit` 0.17.1, `@a2ui/web_core` 0.18.0, `@modelcontextprotocol/ext-apps` 2.2.0, MCPJam Inspector 3.33.0 und Claude Desktop über `mcp-remote` 0.19.0.

## Kurz

A2UI funktioniert im Portal, aber nur über einen Umweg. Kein MCP-Host stellt A2UI selbst dar. Deshalb liefert der Orchestrator eine MCP App aus, die A2UI rendert. Die Fachagenten beschreiben ihre Oberflächen in A2UI, der Patient bucht per Klick. Ein Klick geht per Tool aus der App am Modell vorbei an den Agenten und ändert die Ansicht an Ort und Stelle. Danach meldet die App den Stand als Modellkontext. In Claude Desktop gelang der ganze Ablauf, das Modell kannte danach die Buchung. In MCPJam funktioniert die Ansicht, das Modell erfährt Klicks aber nicht.

Empfehlung: Für dieses Portal mit zwei gleichartigen Fachagenten ist eine reine MCP App ohne A2UI billiger. A2UI lohnt sich erst, wenn viele oder fremde Agenten ihre eigenen Oberflächen liefern sollen, ohne dass das Portal sie kennt. Der Prototyp bleibt als optionaler Weg im Code. Clients ohne MCP Apps und die REST-Schnittstelle merken davon nichts.

## Wo die Oberfläche entsteht und gerendert wird

```
Fachagent ── A2A 1.0 + A2UI-Erweiterung ──> Orchestrator ── MCP ──> Host (ChatGPT, MCPJam, …)
 baut createSurface                          legt A2UI ins            zeigt ui://medical-portal/appointment
 (Basis-Katalog)                             Tool-Ergebnis            im iframe, die App rendert A2UI
                                                                      Klick → conversation_action
                                                                      → ui/update-model-context
```

- Der Fachagent baut die Oberfläche, denn er kennt Optionen, Phase und Buchung. Er tut das nur, wenn die Nachricht einen A2UI-Renderer ankündigt (`a2uiRendererCapabilities` in den Metadaten).
- Der Orchestrator kündigt A2UI nur an, wenn der MCP-Client bei der Initialisierung MCP Apps angekündigt hat (`io.modelcontextprotocol/ui`). Dann legt er die A2UI-Nachrichten ins Ergebnis von `conversation_step`: in `_meta["org.a2ui/ui"].messages`. Der Antworttext für das Modell nennt dann nur noch die erste Zeile der Agentenantwort.
- Die MCP App (`a2ui-mcp-app`) ist eine einzelne HTML-Datei mit gebündeltem Renderer. Der Host lädt sie über `_meta.ui.resourceUri` bzw. `openai/outputTemplate` und reicht ihr das Tool-Ergebnis durch.
- Ein Klick ruft das Tool `conversation_action` auf, das nur die App sieht. Der Orchestrator leitet ihn ohne erneutes Routing als A2UI-Aktion über A2A an den zugewiesenen Agenten. Der Agent behandelt ihn wie die entsprechende Texteingabe („2“, „ja“, „nein“). Die App zeigt die Antwort in derselben Ansicht.
- Danach meldet die App den Antworttext des Agenten per `ui/update-model-context`. Der Host gibt ihn mit der nächsten Nachricht ans Modell, eine neuere Meldung ersetzt die ältere.

## Stand von A2UI

- Die Spezifikation 1.0 ist stabil genug: `createSurface` mit flacher Komponentenliste, Basis-Katalog, Aktionen mit Kontext.
- Renderer gibt es nur für das Web (Lit, Angular, React über `web_core`). Ein SDK für JVM oder Kotlin fehlt. Die Agenten erzeugen die Nachrichten als einfache Maps, das ist überschaubar.
- `@a2ui/lit` 0.17.1 exportiert noch keinen Pfad `v1_0`. Das versionsneutrale Element `<a2ui-surface>` mit dem Katalog aus `@a2ui/web_core/catalogs/basic/v1` rendert 1.0 aber korrekt.
- Kein MCP-Host rendert A2UI selbst. Die MCP-Bindung mit `a2ui://`-Ressourcen nützt erst, wenn Hosts sie unterstützen. Bis dahin braucht es eine MCP App als Renderer.

## Erfahrungen aus dem Prototyp

- **Ankündigung bis in den Graph:** Der A2A-Server von Spring AI Agent gibt nur die Parts einer Nachricht an den Graph weiter, keine Metadaten. Ein eigener `AgentExecutor` vor dem Adapter macht aus der Ankündigung einen internen Daten-Part und aus einem Klick die entsprechende Texteingabe. Das sind rund 60 Zeilen.
- **Renderer-Eigenheiten:** `Text` kennt nur `body` und `caption`, Überschriften sind als Markdown vorgesehen. Der Lit-Renderer zeigt Markdown aber wörtlich an, solange die App ihm keinen Übersetzer gibt. Die App bringt deshalb einen kleinen mit, der nur Überschriften kennt und HTML maskiert, denn der Renderer fügt das Ergebnis ungeprüft ein.
- **Icons:** Die benannten Icons des Katalogs brauchen die Schriftart „Material Icons“. Ohne sie steht dort das Wort, und nachladen darf die App nicht. `Icon` nimmt aber auch einen eigenen SVG-Pfad. So zeigen die Agenten Zahn und Auge zur Unterscheidung der Fachgebiete, jeweils aus ihrer eigenen Konfiguration.
- **Farben:** Ein eigenes Feld für Farben hat `createSurface` in 1.0 nicht, nur Zusatzangaben in `metadata.extensions`. Das Aussehen bestimmt die App über CSS-Variablen `--a2ui-*`. Die Agenten schicken dort nur ihren Farbton mit (`portalAccentHue`), der Zahnarzt Blaugrün, der Augenarzt Violett. Die App leitet daraus mit `oklch()` alle Akzentfarben ab. So kennt sie keine Fachgebiete, und die Schrift bleibt bei jedem Farbton lesbar. Andere Renderer werten die Zusatzangabe nicht aus. Im Durchlauf in Claude Desktop am 23.12.2026 passten die Farben.
- **Hell und dunkel:** Die App übernimmt die Einstellung des Hosts, sofern er sie nennt. Der Renderer setzt dafür auf `light-dark()`. Vite ersetzte die Funktion im eigenen CSS zuerst durch eine Abfrage des Betriebssystems, die Farben folgten dem Host dann nicht. Ein passendes `cssTarget` verhindert das. Der Durchlauf in Claude Desktop am 23.12.2026 mit beiden Fachgebieten in hell und dunkel war in Ordnung.
- **Strikte CSP der Hosts:** Die Hosts laden die App in einem iframe ohne `unsafe-eval`. zod prüft beim ersten Parsen mit `Function('')`, ob `eval` erlaubt ist. Die CSP meldet das als Verstoß, obwohl der Fehler abgefangen wird. MCPJam zeigte fünf Funde je Aufruf. `jitless` in einem zuerst importierten Modul beseitigt sie.
- **Bündelgröße:** Die App ist 790 kB groß, gzip 206 kB. Den größten Teil machen Lit, der A2UI-Kern samt zod und das MCP-Apps-SDK aus. Für eine Terminliste ist das viel, für einen generischen Renderer vertretbar.
- **Build:** Das `frontend-maven-plugin` lädt Node 26 und npm in das Modul. Die Versionen stehen in `package-lock.json`, `npm ci` läuft ohne Install-Skripte. Der Maven-Build bleibt ein Befehl.
- **Robustheit nebenbei:** Beim ersten Aufruf nach einem Neustart lieferte ein Agent einmal einen Task, der noch arbeitete (`TASK_STATE_WORKING`). A2A 1.0 erlaubt das. Der Client fragt den Task jetzt nach, bis er wartet oder endet (`A2aRestClient`). Außerdem scheiterte `get_conversation_state` an Zeitstempeln (`Instant`), sobald eine Unterhaltung Nachrichten hatte. Auch das ist behoben.

## Verhalten der Hosts

| | Claude Desktop | MCPJam 3.33.0 | ChatGPT |
|---|---|---|---|
| Ressource im `content` an die App | nein, Platzhaltertext `[Resource from … at a2ui://…]` | ja | ungeprüft |
| `_meta` des Ergebnisses an die App | ja | ja | laut Entwicklerberichten nein |
| `_meta` an das Modell | nein | nein | ungeprüft |
| Ressource an das Modell (bis Phase 7) | ja, das volle JSON, trotz `audience: ["user"]` | ja, trotz `audience: ["user"]` | ungeprüft |
| Modellkontext ans Modell | ja | nein, bestätigt und verworfen | laut Entwicklerberichten nein (Web) |
| Buchung per Klick in einer Ansicht | ja | ja | ungeprüft |
| Modell kennt die Buchung danach | ja | nein | ungeprüft |

In Claude Desktop antwortete das Modell nach Buchung per Klick und Bitte um einen Augenarzttermin: Laut Ansicht sei schon ein Zahnarzttermin reserviert, es prüfe das im Portal. Dann nannte es die Buchungsreferenz. Den Modellkontext behandelt Claude also als Hinweis, den es nachprüft.

Beide Hosts setzen über die Ansicht eigenen Text. Ein Hinweis im Ergebnis, die Ansicht zeige die Optionen, half nicht: Claude Desktop und Claude Haiku 5.5 in MCPJam schrieben sie trotzdem als Tabelle. Auch ein gekürzter Antworttext half allein nicht, denn das Modell las die Optionen aus der A2UI-Ressource. Claude Desktop gab sie auf Nachfrage wörtlich wieder: den Platzhalter, dahinter das volle JSON. Erst ohne Ressource und mit gekürztem Antworttext fehlen dem Modell die Einzelheiten; die vollständige Antwort bleibt gespeichert.

Das hat eine Kehrseite: Claude Haiku 5.5 in MCPJam wollte die Optionen trotzdem sehen und rief `conversation_step` mit einer selbst formulierten Nachricht auf („Bitte zeige mir die 4 Zahnarzttermine …“). Der Agent las die Zahl als Auswahl und merkte Option 4 vor. Seitdem verlangt die Beschreibung von `userMessage` die Nachricht des Patienten wörtlich und verbietet eigene Nachrichten. Ein Verweis auf `get_conversation_state` im gekürzten Text führte dazu, dass das Modell es von sich aus aufrief und die Liste wieder schrieb; er ist wieder entfernt. Danach verwies Haiku nur noch auf die Ansicht.

Ganz dicht war das nicht: Am 22.12.2026 schrieb Claude Desktop nach einer zweiten Suche doch wieder alle Praxen mit Zeiten und Nummern als Tabelle. In der Sitzung gab es drei Tool-Aufrufe mehr als Nachrichten und Klicks, vermutlich `get_conversation_state`, das den vollen Verlauf lieferte. Seitdem kürzt das Portal für Clients mit MCP Apps auch den Verlauf. Die volle Antwort bleibt gespeichert und ist über REST und für Clients ohne Ansicht lesbar.

Nebenbei verschwand die Wartezeit: Mit der langen Antwort samt Tabelle erschien die erste Ansicht in Claude Desktop erst nach über 30 Sekunden, mit dem gekürzten Text sofort. Das Portal antwortete beide Male in gut 3 Sekunden.

Weitere Beobachtungen:
- Claude Desktop legte in einem Chat nach einem Neustart für `conversation_step` keine Ansicht an: kein `resources/read`, keine Einträge der MCP Apps im Log, obwohl das Portal dieselbe Antwort lieferte wie sonst. In einem neuen Chat erschien die Ansicht wieder.
- MCPJam spielt jede Nachricht zugleich in den Ansichten „Claude“, „ChatGPT“ und „Cursor“ ab, die ChatGPT-Emulation nutzt `openai/outputTemplate`.
- Der erste Klick kurz nach dem Erscheinen einer Oberfläche ging in MCPJam zweimal ins Leere. MCPJam scrollt den Verlauf noch nach, der Knopf verschiebt sich unter dem Mauszeiger.
- CSP-Funde: fünf je Aufruf, nach der zod-Einstellung keine mehr.

In ChatGPT selbst ist die App nicht geprüft. Das braucht eine öffentliche HTTPS-Adresse über einen Tunnel.

## Wie das Modell des Hosts von Klicks erfährt

Der Weg dahin hatte drei Stufen.

1. **Phase 5, Klick per Tool:** Ein Klick ging über `conversation_action` direkt an den Agenten. So sieht es der A2UI-Leitfaden für MCP vor. In MCPJam bekam das Modell davon nichts mit: Nach einer Buchung per Klick fragte es bei der nächsten Bitte, welchen Zahnarzttermin es buchen soll. Weder `ui/update-model-context` noch ein Hinweis im nächsten Tool-Ergebnis halfen; MCPJam verwirft das eine, dem anderen misstraute das Modell.
2. **Phase 6, Klick als Nachricht:** Die App schickte jeden Klick per `ui/message` als Nachricht des Patienten. Das Modell blieb im Bild, aber jeder Klick kostete eine Modellrunde von 10 bis 15 Sekunden und hängte eine neue Ansicht unten an den Chat. Das wirkte wie ein Protokoll, nicht wie eine Oberfläche.
3. **Phase 7, Klick per Tool mit Modellkontext:** Ein Versuch in Claude Desktop zeigte, dass der Weg aus Phase 5 trägt, wenn der Host den Modellkontext weitergibt. Die Ansicht ändert sich ohne Modellrunde an Ort und Stelle, das Modell kennt den Stand beim nächsten Schritt. MCPJam ist dafür kein Maßstab, weil es den Modellkontext verwirft.

Einen Rückfall auf `ui/message` gibt es nicht. MCPJam kündigt den Modellkontext an und verwirft ihn trotzdem; die App kann das nicht erkennen, der Rückfall griffe also gerade dort nicht.

Die Lehre zum Transport: Was im `content` liegt, liest das Modell, die Zielgruppe `user` ändert daran in keinem geprüften Host etwas. Claude Desktop gibt eine eingebettete Ressource sogar nur dem Modell und der App einen Platzhalter. `_meta` geht in beiden Hosts an die App und nicht ans Modell. `_meta["org.a2ui/ui"].messages` ist zugleich der Weg, den die A2UI-Erweiterung für MCP bevorzugt. Das Portal schickt die Oberfläche deshalb nur dort.

## Neuladen beim Chatwechsel

Wechselt man in Claude Desktop den Chat und zurück, lädt der Host die App neu und gibt ihr wieder das erste Tool-Ergebnis. Die Ansicht zeigt dann die Suchergebnisse, auch wenn schon gebucht ist. Ein Versuch am 22.12.2026 mit Claude Desktop 19.56994.0 und zusätzlichem Logging hat das für beide Wechsel bestätigt. Die Buchung selbst ist nicht betroffen, sie steht im Portal.

- Den Speicher für Ansichten aus dem MCP-Apps-SDK (`viewState`) bietet Claude Desktop der App nicht an. Das Portal speichert deshalb die letzte Oberfläche, und die App holt sie bei jedem Laden mit `conversation_view`. Im Durchlauf in Claude Desktop am 23.12.2026 blieben Vormerkung und Buchung nach dem Chatwechsel stehen.
- Beim Wechsel erfährt die App nicht, dass sie geschlossen wird.
- Die Ansicht kann eingeklappt erscheinen. Der Host lädt die App dann erst beim Aufklappen. Warum sie manchmal eingeklappt ist, ist nicht belegt.

## Termin in den Kalender

Ein Versuch am 23.12.2026 mit Claude Desktop 19.56994.0 und einem erfundenen Termin:

| Weg | Ergebnis |
|---|---|
| Download über den Host (`ui/download-file`, `.ics`) | abgelehnt mit `isError: true`, ohne Grund; keine Datei angekommen |
| Download per Link in der App | keine Datei angekommen |
| QR-Code mit ganzem Kalender (`VCALENDAR`) | Handy öffnet den Termin in Outlook |
| QR-Code nur mit dem Termin (`VEVENT`) | Handy öffnet den Termin in Outlook |

Warum der Host den Download ablehnt, ist nicht belegt. Geprüft ist nur ein Handy.

Seitdem zeigt die Buchungsansicht einen QR-Code mit dem `VEVENT`. Der Fachagent erzeugt ihn als SVG und schickt ihn in der Komponente `Image` des Basis-Katalogs als `data:`-Adresse. Die App blieb dafür unverändert: Hier zahlt sich A2UI aus, weil der Agent seine Ansicht erweitern kann, ohne dass das Portal davon weiß. Die Oberfläche nach der Buchung wächst dadurch auf rund 17.000 Zeichen, fast alles davon ist das Bild. Es liegt nur in `_meta`, das Modell sieht es nicht.

Im ersten Durchlauf in Claude Desktop erschien der QR-Code und blieb nach einem Chatwechsel stehen. Die Uhrzeit stimmte aber nicht: Sie stand in UTC im Code, und Outlook trug den Termin um 11:00 als „10:00 (GMT)“ ein. Seitdem steht die Ortszeit ohne Zeitzone im Code, und im zweiten Durchlauf stimmte die Uhrzeit. Der Ort zeigte noch einen Rückstrich vor dem Komma, weil das Handy die Maskierung aus RFC 5545 nicht auflöst. Der Eintrag verzichtet deshalb auf solche Zeichen. Danach war der Eintrag im Kalender richtig.

## Umfang im Modellkontext

Bis zu Phase 7 lagen die A2UI-Nachrichten als Ressource im `content` des Tool-Ergebnisses. Hosts gaben sie an das Modell und belasteten damit den Kontext. Gemessen beim Zahnarztdialog (Zeichen):

| Schritt | Text und Daten | A2UI zusätzlich |
|---|---:|---:|
| Suchergebnisse (4 Optionen) | 782 | 3369 |
| Auswahl vorgemerkt | 659 | 1337 |
| Gebucht | 679 | 741 |

Bei der Ergebnisliste ist A2UI gut viermal so groß wie die Antwort selbst. Die Zielgruppe `user`, die der A2UI-Leitfaden empfiehlt, hielt sie nicht vom Modell fern. Seit Phase 7 liegt A2UI nur in `_meta`; das Modell sieht davon nichts, und die Ergebnisliste kostet es nur noch den gekürzten Antworttext.

## Aufwand

- Neuer Code: rund 520 Zeilen. Davon sind 350 Kotlin (A2UI-Baustein, `AgentExecutor`, Oberflächen, MCP App im Orchestrator), 110 TypeScript, HTML und Vite-Konfiguration und 60 das Maven-Modul. Dazu kommen Tests in allen drei Diensten.
- Ein zusätzliches Modul mit Node-Build. Jeder Build lädt beim ersten Mal Node und die npm-Pakete.
- Laufende Pflege: drei schnell bewegte npm-Pakete (`@a2ui/*` unter 1.0, `ext-apps`) und die Kopplung an die Komponenten des Basis-Katalogs.

## Alternativen

- **Reine MCP App ohne A2UI:** Die App rendert aus `structuredContent`, das schon Optionen, Phase und Buchung enthält. Keine Änderung an den Agenten, kein A2UI-Protokoll, kleineres Bündel. Dafür liegt die Oberfläche im Portal, und jeder neue Agententyp braucht dort Code.
- **Nur Text:** So arbeitet das Portal ohne MCP Apps weiter. Für ChatGPT reicht das, ist aber umständlicher als ein Klick.
- **A2UI direkt im Host:** Wäre die schönste Lösung. Sie wartet darauf, dass Hosts die MCP-Bindung von A2UI unterstützen.

## Empfehlung

1. Für dieses Portal die reine MCP App bevorzugen, sobald die Oberfläche produktiv werden soll.
2. A2UI behalten, wenn das Portal Agenten anbinden soll, deren Oberflächen es nicht kennt. Dann zuerst in ChatGPT prüfen, vor allem `_meta` und den Modellkontext.
3. Die Entwicklung der Host-Unterstützung für A2UI beobachten. Mit nativer Darstellung fielen MCP App, Bündel und Node-Build weg.
