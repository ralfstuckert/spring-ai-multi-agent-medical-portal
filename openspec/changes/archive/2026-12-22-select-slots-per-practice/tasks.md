# Tasks

## 1. Datenmodell und Mocks

- [x] 1.1 `practiceId` mit leerem Vorgabewert in `RecommendationOption` und als optionales Feld im MCP-Schema; ein Test liest eine Option ohne das Feld
- [x] 1.2 Provider-Mocks auf Praxen mit je drei bis vier Zeiten umstellen, je Fachgebiet mit einer Uhrzeit in zwei Praxen und einer vollen Stunde; `ProviderMcpMockIntegrationTest` prüft für alle vier Profile mehrere Termine je Praxis, eindeutige IDs und die Buchung der bisherigen IDs `DPA-1`, `DPB-1`, `OPA-1`, `OPB-1`

## 2. Dialog der Fachagenten

- [x] 2.1 Ergebnisse nach Praxis gruppiert sortieren und als Text mit Kopfzeile je Praxis ausgeben; `SpecialistAgentServiceTest` prüft Reihenfolge, durchgehende Nummern und die erste Zeile
- [x] 2.2 Auswahl über ID, Uhrzeit und Nummer mit vier Ergebnissen; Tests für „10:20“ bei mindestens zehn Terminen, „11 Uhr“, „10 Uhr“ ohne freien Termin, `X-12` neben `X-1`, ein Datum wie „23.12.“ und die Rückfrage bei zwei Praxen
- [x] 2.3 Zustimmung und Ablehnung als ganze Wörter, Ablehnung hat Vorrang; Tests für „lieber im Januar“, „ja, ach nein, doch nicht“ und die bisherigen Wendungen
- [x] 2.4 Wechsel des vorgemerkten Termins bei offener Bestätigung nach der Vorrangtabelle in design.md; Tests für jede Zeile der Tabelle, jeweils mit Prüfung, ob und was gebucht wurde
- [x] 2.5 Neustart nach einem Wechsel: Test, dass „ja“ danach den zuletzt vorgemerkten Termin bucht

## 3. Oberfläche und Klicks

- [x] 3.1 `select_option` mit `optionId` statt `number`; Test, dass ein Klick ohne `optionId` nichts vormerkt, und der Test des Klickwegs im Orchestrator nutzt den neuen Kontext
- [x] 3.2 Eine Karte je Praxis mit Zeit-Schaltflächen in Zeilen von höchstens vier und Label mit Praxis und Uhrzeit; Vertragstests beider Agenten prüfen Karten und Schaltflächen
- [x] 3.3 Bestätigung mit „Andere Zeiten“, „Termin buchen“ und „Andere Praxis“; Vertragstests prüfen Wechsel per Klick, Rückkehr zur Übersicht, eine Praxis mit nur einem Termin und die Buchung

- [x] 3.4 Verlauf in MCP-Ergebnissen für Clients mit MCP Apps kürzen; MCP-Tests: `get_conversation_state` und `cancel_conversation` ohne Optionen mit Ansicht, volle Liste ohne MCP Apps und über REST, einzeilige Antworten unverändert

## 4. Doku

- [x] 4.1 `README.md`: Ablauf der Vorführung mit Zeitwahl, Wechsel und den neuen Schaltflächen; gegen die laufende Demo gelesen
- [x] 4.2 `docs/medical-services-portal-architecture-plan.md`: `practiceId` und Beschreibung der Oberflächen; mit `grep` geprüft, dass „Andere Option“ und „Wählen“ als Schaltflächen in keiner aktuellen Doku mehr vorkommen
- [x] 4.3 `README.md` und `docs/a2ui-evaluation.md`: gekürzter Verlauf und die Beobachtung aus Claude Desktop

## 5. Gesamtsystem

- [x] 5.1 Alle Tests mit dem Maven-Build ausführen, ohne Fehler
- [x] 5.2 `scripts/smoke-test.sh` um einen Wechsel per Uhrzeit vor der Buchung ergänzen und mit Postgres und echtem LLM ausführen; beide Buchungen gelingen
- [x] 5.3 MCPJam: Zeit wählen, wechseln, zur Übersicht zurück und buchen in einer Ansicht
- [x] 5.4 Claude Desktop: derselbe Ablauf, danach Augenarzt erbeten; das Modell kennt die Buchung und listet die Praxen nicht noch einmal auf (Durchlauf durch dich, Ergebnis festgehalten)

## Workflow follow-up

- Nach deiner Freigabe den Change archivieren und committen, ohne Push.
