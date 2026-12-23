# Tasks

## 1. Fehlende Ansicht klären

- [x] 1.1 Vorläufigen Stand bauen, der nicht committet wird: Das Portal protokolliert MCP-Anfragen mit Methode und Tool-Name, die App meldet Start, Tool-Ergebnis, Zeichnen und Schließen samt Fähigkeiten des Hosts; prüfen, dass ein Laden auf einer lokalen Testseite im Log erscheint
- [x] 1.2 Claude Desktop: Termin buchen, zweimal den Chat wechseln (Durchlauf durch dich); aus dem Log ablesen, ob die App bei jedem Wechsel geladen wurde
- [x] 1.3 Vorläufigen Stand zurücknehmen (`git diff` zeigt keinen Code) und das Ergebnis in `docs/a2ui-evaluation.md` festhalten; wurde die App geladen und blieb leer, zuerst design.md ergänzen

## 2. Portal

- [x] 2.1 Flyway-Migration `V3` mit der Spalte `surface`; Repository speichert und liest die Oberfläche getrennt vom Snapshot; Test: ersetzen, leeren, Unterhaltung ohne Oberfläche
- [x] 2.2 Orchestrator speichert die Oberfläche nach jeder Agentenantwort und behält sie bei einer Rückfrage; Tests für Schritt, Klick, Rückfrage und Schritt über REST
- [x] 2.3 Tool `conversation_view` nur für die App; MCP-Tests: Stand nach Vormerkung und Buchung, ohne Oberfläche, unbekannte ID, Sichtbarkeit, Verlauf unverändert, Oberfläche nicht in `get_conversation_state`
- [x] 2.4 Klick auf eine abgeschlossene Unterhaltung liefert die Buchung; Test: kein Aufruf des Agenten, Status `COMPLETED`, Verlauf unverändert, neue Chat-Nachricht beginnt weiterhin einen Dialog
- [x] 2.5 `README.md`: Wiederherstellen, das neue Tool und das Aufklappen der Ansicht in Claude Desktop beschreiben; die genannten Tool-Namen gegen `tools/list` prüfen

## 3. App

- [x] 3.1 App holt beim Laden den Stand, zeigt erst danach die Oberfläche und fällt nach Fehler, zwei Sekunden oder fehlender Oberfläche auf das Tool-Ergebnis zurück; `npm run build` läuft durch
- [x] 3.2 Mit einer lokalen Testseite als Host prüfen (nicht committet): erstes Laden, Neuladen nach Vormerkung und nach Buchung, Portal nicht erreichbar, verspätete Antwort

## 4. Gesamtsystem

- [x] 4.1 `mvn verify` und `scripts/smoke-test.sh` laufen durch
- [x] 4.3 Claude Desktop: buchen, Chat wechseln und zurück; lädt der Host die Ansicht, zeigt sie die Buchung (Durchlauf durch dich, Ergebnis in `docs/a2ui-evaluation.md`)

Nicht geprüft: 4.2, der Ablauf in MCPJam. MCPJam verlangt inzwischen einen Anmelde-Token im Browser. Mit dem Nutzer am 23.12.2026 vereinbart, darauf zu verzichten. Erstes Laden, Vormerken und Buchen sind auf der lokalen Testseite (3.2) und in Claude Desktop (4.3) geprüft.
