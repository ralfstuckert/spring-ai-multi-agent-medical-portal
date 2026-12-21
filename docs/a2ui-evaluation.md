# Bewertung: A2UI im Medical Services Portal

Stand: 21.12.2026, Phase 5 (`evaluate-a2ui`), Klickweg überarbeitet in Phase 6 (`prepare-demo`). Geprüft mit A2UI 1.0, `@a2ui/lit` 0.17.1, `@a2ui/web_core` 0.18.0, `@modelcontextprotocol/ext-apps` 2.2.0 und MCPJam Inspector 3.33.0.

## Kurz

A2UI funktioniert im Portal, aber nur über einen Umweg. Kein MCP-Host stellt A2UI selbst dar. Deshalb liefert der Orchestrator eine MCP App aus, die A2UI rendert. Die Fachagenten beschreiben ihre Oberflächen in A2UI, der Patient bucht per Klick. Ein Klick geht als Nachricht des Patienten über das Sprachmodell des Hosts, sonst verliert das Modell den Faden. In MCPJam gelang das als MCP-Apps-Host und als ChatGPT-Emulation.

Empfehlung: Für dieses Portal mit zwei gleichartigen Fachagenten ist eine reine MCP App ohne A2UI billiger. A2UI lohnt sich erst, wenn viele oder fremde Agenten ihre eigenen Oberflächen liefern sollen, ohne dass das Portal sie kennt. Der Prototyp bleibt als optionaler Weg im Code. Clients ohne MCP Apps und die REST-Schnittstelle merken davon nichts.

## Wo die Oberfläche entsteht und gerendert wird

```
Fachagent ── A2A 1.0 + A2UI-Erweiterung ──> Orchestrator ── MCP ──> Host (ChatGPT, MCPJam, …)
 baut createSurface                          legt A2UI ins            zeigt ui://medical-portal/appointment
 (Basis-Katalog)                             Tool-Ergebnis            im iframe, die App rendert A2UI
                                                                      Klick → ui/message → Modell
                                                                      → conversation_step
```

- Der Fachagent baut die Oberfläche, denn er kennt Optionen, Phase und Buchung. Er tut das nur, wenn die Nachricht einen A2UI-Renderer ankündigt (`a2uiRendererCapabilities` in den Metadaten).
- Der Orchestrator kündigt A2UI nur an, wenn der MCP-Client bei der Initialisierung MCP Apps angekündigt hat (`io.modelcontextprotocol/ui`). Dann legt er die A2UI-Nachrichten als eingebettete Ressource (`application/a2ui+json`) ins Ergebnis von `conversation_step`.
- Die MCP App (`a2ui-mcp-app`) ist eine einzelne HTML-Datei mit gebündeltem Renderer. Der Host lädt sie über `_meta.ui.resourceUri` bzw. `openai/outputTemplate` und reicht ihr das Tool-Ergebnis durch.
- Ein Klick schickt dem Host per `ui/message` eine Nachricht im Namen des Patienten, etwa „Ich wähle Option 2.“. Den Text legt der Fachagent im Feld `message` des Aktionskontexts fest, die App kennt den Dialog nicht. Das Modell des Hosts ruft damit `conversation_step` auf wie bei getipptem Text. Nach dem Klick sperrt die Ansicht ihre Schaltflächen; die Antwort kommt als neue Ansicht.
- Zwischen Orchestrator und Agent kann ein Klick auch als A2UI-Aktion über A2A gehen. Der Agent behandelt ihn wie die entsprechende Texteingabe („2“, „ja“, „nein“). Der Orchestrator nutzt das derzeit nicht.

## Stand von A2UI

- Die Spezifikation 1.0 ist stabil genug: `createSurface` mit flacher Komponentenliste, Basis-Katalog, Aktionen mit Kontext.
- Renderer gibt es nur für das Web (Lit, Angular, React über `web_core`). Ein SDK für JVM oder Kotlin fehlt. Die Agenten erzeugen die Nachrichten als einfache Maps, das ist überschaubar.
- `@a2ui/lit` 0.17.1 exportiert noch keinen Pfad `v1_0`. Das versionsneutrale Element `<a2ui-surface>` mit dem Katalog aus `@a2ui/web_core/catalogs/basic/v1` rendert 1.0 aber korrekt.
- Kein MCP-Host rendert A2UI selbst. Die MCP-Bindung mit `a2ui://`-Ressourcen nützt erst, wenn Hosts sie unterstützen. Bis dahin braucht es eine MCP App als Renderer.

## Erfahrungen aus dem Prototyp

- **Ankündigung bis in den Graph:** Der A2A-Server von Spring AI Agent gibt nur die Parts einer Nachricht an den Graph weiter, keine Metadaten. Ein eigener `AgentExecutor` vor dem Adapter macht aus der Ankündigung einen internen Daten-Part und aus einem Klick die entsprechende Texteingabe. Das sind rund 60 Zeilen.
- **Renderer-Eigenheiten:** Der Basis-Katalog erlaubt in `Text` einfaches Markdown, der Lit-Renderer zeigt es aber wörtlich an. Die Agenten verzichten deshalb auf Markdown. Für `Text` gibt es nur `body` und `caption`, keine Überschriften.
- **Strikte CSP der Hosts:** Die Hosts laden die App in einem iframe ohne `unsafe-eval`. zod prüft beim ersten Parsen mit `Function('')`, ob `eval` erlaubt ist. Die CSP meldet das als Verstoß, obwohl der Fehler abgefangen wird. MCPJam zeigte fünf Funde je Aufruf. `jitless` in einem zuerst importierten Modul beseitigt sie.
- **Bündelgröße:** Die App ist 790 kB groß, gzip 206 kB. Den größten Teil machen Lit, der A2UI-Kern samt zod und das MCP-Apps-SDK aus. Für eine Terminliste ist das viel, für einen generischen Renderer vertretbar.
- **Build:** Das `frontend-maven-plugin` lädt Node 26 und npm in das Modul. Die Versionen stehen in `package-lock.json`, `npm ci` läuft ohne Install-Skripte. Der Maven-Build bleibt ein Befehl.
- **Robustheit nebenbei:** Beim ersten Aufruf nach einem Neustart lieferte ein Agent einmal einen Task, der noch arbeitete (`TASK_STATE_WORKING`). A2A 1.0 erlaubt das. Der Client fragt den Task jetzt nach, bis er wartet oder endet (`A2aRestClient`). Außerdem scheiterte `get_conversation_state` an Zeitstempeln (`Instant`), sobald eine Unterhaltung Nachrichten hatte. Auch das ist behoben.

## Verhalten in MCPJam

| Prüfung | Ergebnis |
|---|---|
| App-Ressource und `_meta` am Tool | erkannt, „Supported by 8“ Hosts |
| Claude-Ansicht (MCP Apps) | Zahnarzttermin per Klick gebucht: Liste → Auswahl → Buchen |
| ChatGPT-Emulation (`openai/outputTemplate`) | Augenarzttermin per Klick gebucht, mit „Andere Option“ als Umweg |
| Klick als Nachricht (`ui/message`) | Zahnarzttermin per Klick gebucht, danach Augenarzttermin erbeten; das Modell kennt die Buchung |
| CSP-Funde | fünf je Aufruf, nach der zod-Einstellung keine mehr |

Auffällig: Der erste Klick kurz nach dem Erscheinen einer Oberfläche ging zweimal ins Leere. MCPJam scrollt den Verlauf noch nach, der Knopf verschiebt sich unter dem Mauszeiger. Das liegt am Host, nicht an der App.

In ChatGPT selbst ist die App nicht geprüft. Das braucht eine öffentliche HTTPS-Adresse über einen Tunnel.

## Wie das Modell des Hosts von Klicks erfährt

Im ersten Entwurf ging ein Klick über das Tool `conversation_action`, das nur die App sieht (`visibility: ["app"]`), direkt an den Agenten. So sieht es der A2UI-Leitfaden für MCP vor. Das Modell des Hosts bekam davon nichts mit: Nach einer Buchung per Klick fragte es bei der nächsten Bitte, welchen Zahnarzttermin es buchen soll. Versuche in MCPJam (Claude-Ansicht, Claude Haiku 5.5):

| Weg | Ergebnis |
|---|---|
| App meldet den Stand per `ui/update-model-context` | MCPJam bestätigt die Meldung, gibt sie aber nicht ans Modell weiter (weder Systemprompt noch Verlauf). Für ChatGPT berichten Entwickler, dass es die Meldung im Web verwirft. |
| Orchestrator meldet die Buchung im nächsten Tool-Ergebnis | Das Modell sieht den Hinweis, misstraut ihm („Du hast noch keine Zahnarztoption ausgewählt“) oder übergeht ihn, auch wenn er sagt, dass der Patient selbst geklickt hat. |
| Klick als Nachricht des Patienten per `ui/message` | Das Modell ruft `conversation_step` auf, bucht und kennt die Buchung bei der nächsten Bitte. |

Der gewählte Weg kostet eine Modellrunde je Klick, in MCPJam etwa 10 bis 15 Sekunden, und die Klicks stehen als Nachrichten im Chat. Dafür bleibt das Modell im Bild, und der Klick ist ehrlich das, was er fachlich ist: eine Abkürzung zum Tippen. Ohne `ui/message` beim Host zeigt die Ansicht den Text zum Abtippen.


## Umfang im Modellkontext

Die A2UI-Nachrichten liegen im `content` des Tool-Ergebnisses. Hosts, die `content` an das Modell geben, belasten damit den Kontext. Gemessen beim Zahnarztdialog (Zeichen):

| Schritt | Text und Daten | A2UI zusätzlich |
|---|---:|---:|
| Suchergebnisse (4 Optionen) | 782 | 3369 |
| Auswahl vorgemerkt | 659 | 1337 |
| Gebucht | 679 | 741 |

Bei der Ergebnisliste ist A2UI gut viermal so groß wie die Antwort selbst. Die Ressource trägt deshalb `audience: ["user"]`, wie es der A2UI-Leitfaden empfiehlt; MCPJam gibt sie trotzdem ans Modell weiter. Die Oberfläche als `a2ui://`-Ressource im Ergebnis ist der Weg, den A2UI für MCP vorsieht. Die Kosten im Modellkontext sind eine Grenze der heutigen Hosts. `_meta` ist keine Lösung, solange ChatGPT es nicht an die App weitergibt.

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
2. A2UI behalten, wenn das Portal Agenten anbinden soll, deren Oberflächen es nicht kennt. Dann zuerst in ChatGPT prüfen.
3. Die Entwicklung der Host-Unterstützung für A2UI beobachten. Mit nativer Darstellung fielen MCP App, Bündel und Node-Build weg.
