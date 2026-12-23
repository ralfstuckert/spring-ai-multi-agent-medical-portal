# Tasks

## 1. Speichern mit Version

- [x] 1.1 Fehler nachstellen: Integrationstest, in dem der Fachagent wartet, bis der Abbruch gespeichert ist; er schlägt vor der Änderung fehl, weil der Status wieder `ACTIVE` ist
- [x] 1.2 Migration V4 mit der Spalte `version`; prüfen, dass der Orchestrator mit H2 im Test startet
- [x] 1.3 Repository: Anlegen und Ändern trennen, Stand mit Version lesen, Ändern nur bei passender Version; Tests: passende Version erhöht sie, veraltete ändert nichts, die Oberfläche bleibt ohne neue erhalten

## 2. Konflikte auflösen

- [x] 2.1 Abbruch bei einem Konflikt auf den neuen Stand anwenden; der Test aus 1.1 läuft durch, auch für einen Klick
- [x] 2.2 Ergebnis einer Nachricht oder eines Klicks nach der Tabelle in design.md anwenden; je Zeile ein Test, dazu: der Fachagent wird nur einmal aufgerufen, die Zahl der Versuche ist begrenzt
- [x] 2.3 Schnittstellen prüfen: Test, dass `version` weder in REST noch im Ergebnis von `get_conversation_state` erscheint

## 3. Gesamtsystem

- [x] 3.1 `mvn verify` und `scripts/smoke-test.sh` laufen durch, damit auch V4 mit Postgres
- [x] 3.2 Am laufenden Stack: Nachricht senden, währenddessen mit `scripts/mcp-curl-demo.sh cancel` abbrechen; `get_conversation_state` meldet danach `CANCELLED`
