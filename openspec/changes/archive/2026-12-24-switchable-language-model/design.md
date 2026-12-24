# Design

## Context

Den Anlass nennt proposal.md. Zwei Klassen rufen das Sprachmodell auf: `LlmConversationAgentRouter` wählt im Orchestrator den Fachagenten, `LlmSearchRequestReader` liest in beiden Fachagenten Stadt und Datum. Beide nehmen das `ChatModel` von Spring AI entgegen und verlangen JSON im Prompt.

Das abgeleitete Kreuzfahrt-Portal hat dieselbe Änderung am 24.12.2026 umgesetzt, mit denselben Versionen (Spring AI 2.1.1). Die folgenden Ergebnisse stammen von dort:

| Einstellung | Ergebnis |
|---|---|
| beide Starter, keine Auswahl | zwei `ChatModel`-Beans, die Dienste könnten nicht starten |
| `spring.ai.model.chat=openai` oder `anthropic` | genau ein `ChatModel` |
| Claude gewählt, gar kein Wert für den OpenAI-Key | Start scheitert, weil OpenAI auch Modelle für Bilder, Embeddings und anderes anlegt |
| Antwort von Claude mit Denkschritt vor dem Text | `content()` liefert nur den Text, das JSON ist lesbar |
| Denktiefe (`output-config.effort`) in der YAML-Datei | Start scheitert, Spring kann den Wert nicht umwandeln |

Hier bestätigt: die Auswahl mit `spring.ai.model.chat`, der Start mit Claude ohne Key für OpenAI und die Antwort mit Denkschritt.

## Goals / Non-Goals

**Goals:**
- Umschalten ohne neuen Build und ohne Verzweigung im Code.
- Ein Schalter für alle drei Dienste.

**Non-Goals:**
- Verschiedene Anbieter je Dienst oder ein Wechsel im laufenden Betrieb.
- Ausweichen auf den anderen Anbieter bei einem Ausfall.
- Eigene Prompts je Anbieter.
- Anmeldung mit dem Claude-Abo. Eigene Anwendungen brauchen einen API-Key.

## Decisions

**Die Umgebungsvariable `MEDICAL_LLM` wählt den Anbieter**, mit den Werten `openai` und `anthropic`. Jeder Dienst setzt damit `spring.ai.model.chat: ${MEDICAL_LLM:openai}`, so vergibt Spring AI genau ein `ChatModel`. Die Werte sind die von Spring AI, es braucht keine Übersetzung.
- Verworfen: Spring-Profile. Sie bräuchten je Dienst weitere Dateien für einen einzigen Wert.
- Verworfen: am gesetzten Key erkennen. Wer beide Keys gesetzt hat, wüsste nicht, welcher Anbieter läuft.

**Beide Starter sind immer eingebunden.** Das macht die JARs größer, dafür genügt zum Wechseln ein Neustart mit `--skip-build`.
- Verworfen: Maven-Profile. Umschalten hieße neu bauen.

**Als Modell dient `claude-haiku-5-5`.** Die Aufgaben sind klein, und der Patient wartet auf die Antwort. Das Modell steht ausdrücklich in der Konfiguration, denn Spring AI nähme sonst ein älteres. Ein anderes lässt sich mit `SPRING_AI_ANTHROPIC_CHAT_MODEL` setzen.

**Zeitlimit und Wiederholungen wie bei OpenAI:** 10 Sekunden und eine Wiederholung in den Fachagenten, im Orchestrator wie bisher ohne eigene Werte. Temperatur und ähnliche Werte bleiben ungesetzt, die Claude API lehnt sie ab. Die Denktiefe bleibt beim Standard des Modells, denn Claude antwortet schneller als OpenAI. Gemessen am 24.12.2026 mit neun Dialogen, je dreimal, vier Dialoge gleichzeitig:

| Modell | Schritte | Median | 90 % höchstens | längster Schritt |
|---|---|---|---|---|
| `claude-haiku-5-5` | 33 | 2,0 s | 2,8 s | 3,3 s |
| `gpt-5-mini` | 33 | 4,2 s | 5,8 s | 6,1 s |

Gemessen ist ein ganzer Gesprächsschritt im Portal, nicht der einzelne Modellaufruf.

**Der Platzhalter `disabled` für einen fehlenden OpenAI-Key bleibt** und kommt für Claude dazu. So legt Spring AI die ungenutzten OpenAI-Modelle an, ohne sie je aufzurufen.
- Verworfen: jede ungenutzte Modellart einzeln abschalten. Das wären mehrere Zeilen je Dienst ohne sichtbare Wirkung.

**Beide Skripte prüfen Wahl und Key mit derselben Funktion**, vor dem Build. Sie liegt in `scripts/language-model.sh`, das `demo-stack.sh` und `smoke-test.sh` einbinden. Anders als im Kreuzfahrt-Portal startet der Smoke-Test hier die Dienste selbst, die Prüfung stünde sonst zweimal da. Ohne sie käme bei einem Tippfehler nur die Meldung von Spring, dass ein `ChatModel` fehlt.

**Die Hilfen für die Tests liegen einmal in `shared-kernel`** und gehen als Test-JAR an die drei Dienste: ein lokaler Ersatzserver für die Claude API und der Start der Modell-Konfiguration aus der echten `application.yml` ohne die Umgebungsvariablen des Rechners.
- Verworfen: je Dienst eine Kopie. Das wären drei gleiche Dateien.

## Risks / Trade-offs

- [Die Prompts sind mit `gpt-5-mini` entstanden, Claude könnte anders entscheiden] → Der Smoke-Test kennt nur „Morgen Zahnarzt/Augenarzt in Berlin“. Deshalb liefen zusätzlich die Beispielsätze aus der Spezifikation `appointment-booking` und eine unklare Anfrage mit beiden Anbietern. Fachagent, Stadt und Datum stimmten in allen Läufen überein, die Prompts sind unverändert. Künftige Änderungen an Prompts gelten für beide Anbieter und werden mit beiden geprüft.
- [Claude denkt vor der Antwort nach, das kostet Zeit] → Gemessen, siehe Zeitlimit und Wiederholungen. Bei Zeitüberschreitungen bräuchte eine geringere Denktiefe eine kleine Konfigurationsklasse, in der YAML-Datei geht es nicht.
- [Claude lehnt eine Nachricht ab und liefert keinen Text] → Die Dienste behandeln das wie eine unlesbare Antwort. Der Fachagent bittet um Wiederholung, im Orchestrator scheitert der Schritt wie bisher bei einem Ausfall des Modells. Tests belegen es.

## Migration Plan

Nichts zu tun: Ohne `MEDICAL_LLM` läuft das Portal wie bisher mit OpenAI.
