# Tasks

## 1. Vergleichsbasis und Spike

- [x] 1.1 Die Aufzeichnung aus Phase 2 um weitere Dialoge erweitern: erneutes Buchen nach einer Buchung, Neustart des Fachagenten während der Auswahl und vor der Bestätigung. Den heutigen Stand zweimal aufzeichnen, beide Läufe stimmen bis auf IDs und Zeitstempel überein
- [x] 1.2 Spike: ein Graph mit einer Unterbrechung und Kotlin-Zustandsobjekt, Zwischenstand als JSON-Text gespeichert; der Lauf setzt mit einer neuen Agent-Instanz korrekt fort (Postgres und echte Neustarts prüft 5.1). Bei Fehlschlag anhalten und melden

## 2. Zwischenstände speichern

- [x] 2.1 Migration V2 mit `agent_checkpoints` in beiden Fachagenten anlegen, V1 bleibt unverändert; Flyway läuft auf H2 und auf einer Postgres-Datenbank, die V1 bereits enthält
- [x] 2.2 Postgres-`CheckpointStore` umsetzen; ein Test prüft Speichern, Lesen, Überschreiben und Löschen

## 3. Dialog als Graph

- [x] 3.1 Graph mit den Knoten aus dem Design in `specialist-agent-core` bauen und `SpecialistAgentService` darauf umstellen; der bestehende Dialogtest läuft für beide Fachgebiete grün
- [x] 3.2 Tests ergänzen für Fortsetzen nach Neustart, erneutes Buchen nach einer Buchung und die Schleifen bei unklarer Eingabe
- [x] 3.3 Alten Zustandsspeicher (`SpecialistSessionRepository`) entfernen; die Tabelle `sessions` bleibt bestehen

## 4. Doku

- [x] 4.1 README um den Graph der Fachagenten und den Hinweis auf neu startende Unterhaltungen ergänzen

## 5. Gesamtsystem prüfen

- [x] 5.1 Aufzeichnung mit dem neuen Stand wiederholen; es gibt keine Abweichung außer IDs und Zeitstempeln
- [x] 5.2 Alle Tests ausführen, auch einen Folgebuild ohne `clean`
- [x] 5.3 `scripts/smoke-test.sh` mit Postgres und echtem LLM ausführen; Zahnarzt- und Augenarzttermin werden gebucht

## Workflow follow-up

- Change nach deiner Abnahme archivieren.
