# Proposal

## Why

Orchestrator und Fachagenten sind auf OpenAI festgelegt. Wer nur einen Zugang zu Claude hat, kann die Demo nicht starten. Dass sich das Sprachmodell ohne Änderung am Code tauschen lässt, zeigt außerdem einen Vorteil von Spring AI. Das abgeleitete Kreuzfahrt-Portal kann das bereits, die Lösung wird von dort übernommen.

## What Changes

- Beim Start lässt sich wählen, ob das Portal OpenAI oder Claude nutzt. Die Wahl gilt für den Orchestrator und beide Fachagenten.
- Ohne Angabe bleibt es bei OpenAI, für vorhandene Umgebungen ändert sich nichts.
- Gebraucht wird nur der API-Key des gewählten Anbieters. Fehlt er oder ist die Wahl ungültig, sagt das Startskript, was zu tun ist.
- Der Smoke-Test läuft mit beiden Anbietern.

## Capabilities

### New Capabilities

- `language-model`: Wahl des Anbieters für das Sprachmodell von Orchestrator und Fachagenten

### Modified Capabilities

- `local-demo`: Das Startskript verlangt den API-Key des gewählten Anbieters statt immer `OPENAI_API_KEY` und lehnt unbekannte Anbieter ab

## Impact

- **Konfiguration:** `application.yml` der drei Dienste und ihrer Tests
- **Skripte:** `scripts/demo-stack.sh` und `scripts/smoke-test.sh`
- **Abhängigkeit:** `spring-ai-starter-model-anthropic` in `specialist-agent-core` und `orchestrator-service`, Version aus dem vorhandenen Spring-AI-BOM 2.1.1
- **Code:** voraussichtlich nur Tests. Der Produktivcode kennt nur das neutrale `ChatModel`.
- **Dokumentation:** README, `docs/entwicklung.md`, `docs/vorfuehrung.md`
- **Voraussetzung:** Die Umsetzung geht ohne Key für Claude. Die Prüfung mit dem echten Modell braucht `ANTHROPIC_API_KEY` und `OPENAI_API_KEY`.
- **Nicht betroffen:** das Modell des Chat-Programms, also Claude Desktop oder ChatGPT
