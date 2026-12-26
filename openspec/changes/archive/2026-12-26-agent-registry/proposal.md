# Proposal

## Why

Die Demo soll zeigen, wie sich Agenten in einem produktiven System finden. Heute steht im Orchestrator eine feste Liste von URLs: Ein neuer Fachagent braucht dort einen Eintrag und einen Neustart. Produktiv würde man die Agenten über ein zentrales Verzeichnis finden, sodass Teams ihre Agenten unabhängig vom Portal ausliefern können.

## What Changes

- Eine kleine Registry führt ein Verzeichnis der laufenden Fachagenten mit ihren Agent-Cards.
- Fachagenten melden sich beim Start selbst an, geben regelmäßig ein Lebenszeichen und melden sich beim Beenden ab. Wer sich nicht mehr meldet, verschwindet nach kurzer Zeit aus dem Verzeichnis.
- Der Orchestrator findet die Fachagenten nur noch über die Registry. **BREAKING:** Die Einstellung `app.orchestrator.agent-base-urls` entfällt.
- Passt kein angemeldeter Fachagent, sagt das Portal, wobei es gerade helfen kann. Ist gar keiner angemeldet, bekommt der Patient eine verständliche Antwort statt eines Fehlers.
- Das Startskript startet die Registry mit und kann einzelne Dienste starten und stoppen. In der Vorführung kommt der Augenarzt-Agent erst während des Chats dazu.
- Die Doku nennt offen, was die Demo gegenüber einem produktiven System vereinfacht.

Nicht enthalten:

- Zugriffsschutz, Freigabe und signierte Agent-Cards, mehrere Instanzen und dauerhafte Speicherung. Sie werden beschrieben, nicht gebaut.
- Suche nach Fähigkeiten in der Registry. Die Auswahl trifft weiter das Sprachmodell des Orchestrators anhand der Agent-Cards.
- Anmeldung der MCP-Server der Arztpraxen.
- Ein drittes Fachgebiet.

## Capabilities

### New Capabilities

- `agent-registry`: An- und Abmelden von Fachagenten und das Verzeichnis der laufenden Agenten

### Modified Capabilities

- `conversation-api`: Welche Fachgebiete es gibt, bestimmen die gerade angemeldeten Fachagenten. Neu sind die Antworten, wenn keiner passt oder keiner angemeldet ist, und das Verhalten bei einem Ausfall der Registry.
- `local-demo`: Der Stack umfasst die Registry, und einzelne Dienste lassen sich starten und stoppen.

## Impact

- **Neues Modul:** `agent-registry-service` auf Port 9083
- **Code:** `specialist-agent-core` (Anmeldung), `orchestrator-service` (Agenten finden, Router-Prompt, Antwort ohne Agenten), `shared-kernel` (Agent-Card als JSON lesen und schreiben)
- **Konfiguration:** `application.yml` von Orchestrator und Fachagenten
- **Skripte:** `scripts/demo-stack.sh`, `scripts/smoke-test.sh`
- **Dokumentation:** README, `docs/a2a-und-a2ui.md`, `docs/entwicklung.md`, `docs/vorfuehrung.md`, Übersichtsbild
- **Abhängigkeiten:** keine neuen Bibliotheken
- **Nicht betroffen:** Dialoge und Oberflächen der Fachagenten, Anbindung der Arztpraxen, Schnittstellen des Portals über MCP und REST
