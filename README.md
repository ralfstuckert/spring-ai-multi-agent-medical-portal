# Medizinisches Portal mit mehreren Agenten

Diese Demo zeigt, wie mehrere KI-Agenten zusammenarbeiten und dabei **ihre eigene Oberfläche in den Chat mitbringen**. Ein Patient bucht in Claude Desktop einen Arzttermin. Die Terminansicht mit ihren Schaltflächen stammt vom zuständigen Fachagenten, nicht vom Chat-Programm und nicht vom Portal.

<a href="docs/images/claude-desktop-zahnarzt.png"><img src="docs/images/claude-desktop-zahnarzt.png" width="800" alt="Claude Desktop zeigt zur Frage nach einem Zahnarzttermin die Terminansicht des Zahnarzt-Agenten"></a>

## Worum es geht

<a href="docs/images/ueberblick.svg"><img src="docs/images/ueberblick.svg" width="600" alt="Claude Desktop ist über MCP mit dem Orchestrator verbunden, dieser über A2A mit Zahnarzt- und Augenarzt-Agent, und diese über MCP mit den Arztpraxen. Die Agenten melden sich bei einer Registry an, der Orchestrator findet sie dort"></a>

1. Der Patient schreibt im Chat, was er braucht.
2. Der **Orchestrator** ist der einzige Eingang zum Portal. Er findet die laufenden Fachagenten über eine **Registry** und wählt mit einem Sprachmodell den passenden.
3. Der **Fachagent** fragt die Arztpraxen seines Fachgebiets nach freien Terminen und schickt mit der Antwort auch die Oberfläche.
4. Der Patient wählt und bucht per Klick. Über die Buchung entscheiden feste Regeln, kein Sprachmodell.

Drei offene Standards machen das möglich:

| Standard | Aufgabe in der Demo |
|---|---|
| **MCP** (Model Context Protocol) | Bindet das Portal als Tool in Claude Desktop ein und die Arztpraxen an die Fachagenten. Die Erweiterung MCP Apps zeigt die Terminansicht im Chat. |
| **A2A** (Agent2Agent) | Darüber sprechen Orchestrator und Fachagenten miteinander. |
| **A2UI** | Darin beschreibt ein Agent seine Oberfläche als Daten, ohne HTML und ohne Skripte. |

**Lohnt sich der Aufwand?** Für zwei ähnliche Agenten wie hier ginge es einfacher, mit einer fest eingebauten Terminansicht. Das Muster zahlt sich aus, wenn viele Agenten oder Agenten anderer Teams eigene Oberflächen mitbringen.

Ärzte, Praxen und Termine sind erfunden, die Anbindung der Arztpraxen ist eine Attrappe mit festen Daten.

## Schnellstart

Gebraucht werden Java 25, Maven, Docker, Node (für die Verbindung zu Claude Desktop) und ein API-Key von OpenAI oder Anthropic.

```bash
export OPENAI_API_KEY=<dein-key>
```

```bash
bash scripts/demo-stack.sh start
```

Statt OpenAI geht auch [Claude als Sprachmodell](docs/entwicklung.md#sprachmodell-wählen). Der erste Start baut alles und dauert länger. Sobald „Der Stack ist bereit.“ erscheint, lässt sich das Portal gleich ausprobieren:

```bash
bash scripts/mcp-curl-demo.sh step --message "Ich brauche morgen einen Zahnarzttermin in Berlin"
```

Die Antwort kommt hier als Text. Für die Ansicht mit Schaltflächen einmalig [Claude Desktop einrichten](docs/vorfuehrung.md#einmalig-einrichten) und dort im Chat schreiben:

> Ich brauche morgen einen Zahnarzttermin in Berlin.

Zum Schluss alles stoppen:

```bash
bash scripts/demo-stack.sh stop
```

## Weiterlesen

| Dokument | Für wen |
|---|---|
| [A2A und A2UI](docs/a2a-und-a2ui.md) | Wer verstehen will, wie Agenten, Portal und Chat zusammenspielen |
| [Die Demo vorführen](docs/vorfuehrung.md) | Wer die Demo zeigen will, mit Ablauf und Hilfe bei Problemen |
| [Entwicklung](docs/entwicklung.md) | Wer am Code arbeitet: Module, Tests, Schnittstellen |
| [Bewertung von A2UI](docs/a2ui-evaluation.md) | Wer überlegt, A2UI selbst einzusetzen |

## Technik

Kotlin auf Java 25, Spring Boot 4.2, Spring AI 2.1 und Postgres. Die Fachagenten führen ihren Dialog mit [Spring AI Agent](https://github.com/spring-projects-experimental/spring-ai-agent), einem experimentellen Projekt. Als Sprachmodell dient `gpt-5-mini` von OpenAI oder wahlweise `claude-haiku-5-5`. Im Chat kommt das Modell von Claude Desktop dazu.
