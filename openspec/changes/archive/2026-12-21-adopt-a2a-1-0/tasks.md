# Tasks

## 1. Spike

- [x] 1.1 Spike: Dialog-Graph als A2A-Server mit Postgres-TaskStore; eine Rückfrage liefert `input-required` mit Text- und Daten-Part, der SDK-Client liest beides, und nach einem Neustart setzt dieselbe Task-ID den Lauf fort. Bei Fehlschlag anhalten und melden (nicht als eigener Wegwerf-Spike, sondern direkt mit der Umsetzung nachgewiesen: Vertragstests mit dem SDK-Client und die Aufzeichnung mit Neustarts)

## 2. Fachagenten auf A2A 1.0

- [x] 2.1 Migrationen V3 (`a2a_tasks`) und V4 (`sessions` löschen) in beiden Fachagenten; V1 und V2 bleiben unverändert, Flyway läuft auf H2 und auf einer Datenbank im Stand von Phase 3
- [x] 2.2 `JdbcTaskStore` umsetzen; ein Test prüft Speichern, Lesen, Überschreiben, Löschen und das Filtern nach Kontext-ID
- [x] 2.3 Dialog-Graph auf A2A-Typen umstellen und nach der Buchung beenden; Zwischenstände mit der Task-ID als Schlüssel; das Limit für Knotenausführungen geht auf den Standardwert zurück
- [x] 2.4 Agent-Card nach A2A 1.0 und den A2A-Server von Spring AI Agent mit eigenem RequestHandler einbinden, alten Controller entfernen; Vertragstests gegen den echten HTTP-Endpunkt decken alle Szenarien aus `specialist-a2a` ab

## 3. Orchestrator und Playground

- [x] 3.1 `HttpA2aAgentClient` auf den SDK-Client 1.4 umstellen, Task-ID wartender Tasks im `workflowState.context` halten; Tests für Fortsetzen, Abschluss nach der Buchung und Wechsel des Agenten
- [x] 3.2 `a2a-playground` auf A2A 1.0 umstellen; es führt einen Dialog bis zur Buchung
- [x] 3.3 `A2aSdkSupport`, seine Tests und das SDK 0.3 entfernen; statt eines Tests verbietet eine Regel des Maven Enforcer im Root-POM `io.github.a2asdk` in allen Modulen

## 4. Doku

- [x] 4.1 README anpassen: A2A 1.0, neue Pfade, Ende des Dialogs nach der Buchung, gelöschte Tabelle `sessions`

## 5. Gesamtsystem prüfen

- [x] 5.1 Die Dialoge der Aufzeichnung aus Phase 3 über A2A 1.0 wiederholen und fachlich vergleichen: Text und Daten stimmen je Schritt überein, abgesehen von den gewollten Abweichungen nach einer Buchung; Neustarts mitten im Dialog eingeschlossen
- [x] 5.2 Alle Tests ausführen, auch einen Folgebuild ohne `clean`
- [x] 5.3 `scripts/smoke-test.sh` an A2A 1.0 anpassen und mit Postgres und echtem LLM ausführen; Zahnarzt- und Augenarzttermin werden gebucht

## Workflow follow-up

- Change nach deiner Abnahme archivieren.
