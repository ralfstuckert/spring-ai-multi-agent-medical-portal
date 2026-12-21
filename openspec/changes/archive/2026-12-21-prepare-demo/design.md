## Context

Den Stack starten heute zwei Wege: sieben `mvn spring-boot:run` in eigenen Terminals (README) oder `scripts/smoke-test.sh`. Der Smoke-Test baut, startet aus den JARs, prüft die Bereitschaft, bucht zwei Termine und räumt alles wieder ab. Er nutzt dafür eine eigene Datenbank, die er am Ende löscht. Für eine Vorführung muss der Stack dagegen laufen bleiben. Siehe proposal.md für die Motivation.

## Goals / Non-Goals

**Goals:**
- Ein Befehl bis zum laufenden Stack, ein Befehl zum Aufräumen, auch nach einem Abbruch.
- Die Vorführung zeigt A2A, Routing und A2UI an einem durchgehenden Beispiel.
- Das Modell des Hosts kennt nach jedem Klick den Stand des Dialogs.

**Non-Goals:**
- Den Smoke-Test auf das neue Skript umstellen.
- Unterhaltungen oder Tasks zwischen zwei Vorführungen zurücksetzen.
- Windows-Unterstützung.

## Decisions

**Bash-Skript mit den JARs statt `spring-boot:run` oder Docker Compose für alle Dienste.** Die JARs starten schneller und genau so, wie der Smoke-Test sie prüft. Docker-Images für sieben Dienste wären ein eigenes Projekt. Das Skript läuft mit der Bash 3.2 von macOS.

**Zustand in `.demo/` im Projektverzeichnis.** Dort liegen je Dienst die Prozess-ID und das Log. Das Verzeichnis kommt in `.gitignore`. Das Projekt-`target/` scheidet aus, weil `mvn clean` es löschen würde, während der Stack läuft. Ein Verzeichnis unter `$TMPDIR` wäre nach einem Neustart weg und schwerer zu finden.

**`stop` prüft vor dem Beenden die Kommandozeile.** Eine gespeicherte Prozess-ID könnte nach einem Neustart des Rechners zu einem anderen Prozess gehören. `stop` beendet einen Prozess deshalb nur, wenn seine Kommandozeile das erwartete JAR enthält. Danach wartet es bis zu 20 Sekunden und beendet notfalls hart.

**Ob Postgres vorher lief, merkt sich `start` in `.demo/`.** So stoppt `stop` den Container nur, wenn `start` ihn gestartet hat. Die Daten bleiben im Volume.

**Datenbank `multiagent` aus `compose.yaml`, nicht wie beim Smoke-Test eine Wegwerf-Datenbank.** Gebuchte Termine und Unterhaltungen bleiben zwischen zwei Starts erhalten. Die Mocks antworten deterministisch, Buchungen stören eine neue Vorführung nicht.

**Build mit `mvn -DskipTests package`, ohne `clean`.** Das spart Zeit bei wiederholten Starts. `--skip-build` überspringt den Build ganz. Einstellungen wie ein anderer Maven-Spiegel kommen wie gewohnt über `MAVEN_ARGS`.

**Bereitschaft wie im Smoke-Test.** Die Mocks gelten als bereit, wenn sie ihre MCP-Tools listen. Die Agenten gelten als bereit, wenn sie ihre Agent-Card liefern, der Orchestrator, wenn `/actuator/health` antwortet. Die Prüfungen übernimmt das Skript sinngemäß, eine gemeinsame Bibliothek mit dem Smoke-Test lohnt sich für zwei Skripte nicht.

**Vorführung in MCPJam über den Chat, mit der Tools-Ansicht als Rückfall.** Im Chat ruft ein LLM `conversation_step` auf, das zeigt den Weg vom Host bis zum Agenten am natürlichsten. Braucht der Chat in MCPJam einen eigenen API-Key oder eine Anmeldung, beschreibt das README die Tools-Ansicht als gleichwertigen Weg. Die Vorführung nutzt dann `conversation_step` direkt. Was zutrifft, klärt die Umsetzung.

**Architekturbild: ein Diagramm für beide Dateien.** Das Mermaid-Diagramm in `docs/medical-portal-architecture.mmd` und im Architekturdokument bleibt identisch. Neu kommen dazu:
- der MCP-Host mit der MCP App im iframe;
- der Weg der Oberfläche: Fachagent → A2A mit A2UI-Erweiterung → Orchestrator → Tool-Ergebnis mit `a2ui://`-Ressource → App;
- der Klick als Nachricht des Patienten über das Modell des Hosts und `conversation_step` zurück zum Agenten.

Das Architekturdokument bekommt einen kurzen Abschnitt „Oberflächen mit A2UI“ mit Verweis auf die Bewertung.

**Ein Klick ist eine Nachricht des Patienten an den Host.** Die App schickt bei einem Klick per `ui/message` eine Nachricht im Namen des Patienten, etwa „Ich wähle Option 2.“. Der Host startet damit eine Modellrunde, das Modell ruft `conversation_step` auf, und das Ergebnis bringt eine neue Ansicht. So steht jeder Schritt im Verlauf des Modells, und es führt den Dialog selbst. Die Versuche in MCPJam haben die Alternativen verworfen:
- `ui/update-model-context` nahm MCPJam an, gab es aber nicht ans Modell weiter. Für ChatGPT berichten Entwickler dasselbe.
- Ein Hinweis auf die Buchung im nächsten Tool-Ergebnis erreichte das Modell, es misstraute ihm aber oder überging ihn, weil der Klick in seinem Verlauf fehlte.

Der Preis ist eine Modellrunde je Klick, in MCPJam etwa 10 bis 15 Sekunden, und die Klicks stehen als Nachrichten des Patienten im Chat. Das ist für einen Dialog, den der Patient genauso gut tippen könnte, ehrlich: Der Klick ist eine Abkürzung zum Tippen.

**Den Text eines Klicks legt der Fachagent fest.** Jede Schaltfläche der Oberfläche trägt im Kontext ihrer A2UI-Aktion ein Feld `message` mit dem Text, den ein Klick schickt: „Ich wähle Option 2.“, „Ja, bitte buchen.“, „Bitte nicht buchen.“. Die App liest nur dieses Feld und kennt weder Aktionsnamen noch Dialog. Fehlt das Feld, schickt die App nichts. Name und übrige Felder der Aktion bleiben, wie sie sind, denn Klicks über A2A (`A2aRestClient.sendAction`, Vertragstests) nutzen sie weiter.

**`conversation_action` entfällt.** Das Tool, `ConversationOrchestratorService.click` und `A2aAgentClient.sendAction` haben nach dem Umbau keinen Aufrufer mehr. Sie zu behalten hieße, einen zweiten Weg zu pflegen, den das Modell nicht sieht. Klicks über A2A zwischen Orchestrator und Agent bleiben in den Agenten erhalten; der Orchestrator nutzt sie nur nicht mehr.

**Eine Ansicht nimmt genau einen Klick an.** Nach dem Klick sperrt die App ihre Schaltflächen und zeigt „Gesendet: …“. Die Antwort kommt als neue Ansicht in einem neuen Tool-Ergebnis. Ältere Ansichten im Verlauf bleiben so sichtbar, schicken aber keine veralteten Auswahlen mehr.

**Ohne `ui/message` bleibt der Chat.** Bietet der Host `message` nicht an oder lehnt er die Nachricht ab, zeigt die App den Text der Schaltfläche als Hinweis zum Abtippen und gibt die Schaltflächen wieder frei.

**`audience: ["user"]` an der A2UI-Ressource.** Die Annotation nach MCP sagt dem Host, dass die Ressource für den Nutzer und nicht für das Modell bestimmt ist. Der A2UI-Leitfaden für MCP empfiehlt sie. MCPJam beachtet sie nicht, andere Hosts können es. Die App liest die Ressource wie bisher.

## Risks / Trade-offs

- **Doppelte Logik in Startskript und Smoke-Test.** Ändert sich ein Port oder eine Bereitschaftsprüfung, müssen beide Skripte angepasst werden. Das ist für eine Demo vertretbar.
- **Mermaid-Syntax prüfen** geht ohne Werkzeug nur per Augenschein. Eine sichere Prüfung braucht `npx @mermaid-js/mermaid-cli`, das ist ein Download und braucht deine Zustimmung.
- **Das Modell formuliert den Klick um.** Es gibt den Text nicht wörtlich an `conversation_step` weiter, sondern kann ihn umschreiben. Die Fachagenten verstehen „2“, „Option 2“ und „ja“; im Versuch kam der Text sinngemäß an. Die Vorführung prüft das bei jedem Klick.
- **Langsamere Klicks.** Jeder Klick kostet eine Modellrunde. Für die Vorführung ist das sichtbar, aber erklärbar.
- **ChatGPT ungeprüft.** `ui/message` gehört zum MCP-Apps-Standard, ob ChatGPT es unterstützt, zeigt erst der Test dort. Ohne Unterstützung bleibt das Tippen.
- **Lange Startzeit beim ersten Start**, weil Maven Node und npm-Pakete lädt. Das Skript sagt beim Bauen, dass das dauern kann.
