# Tasks

## 1. Vergleichsbasis schaffen

- [x] 1.1 Heutige Antworten der beiden Fachagenten und vier Mocks aufzeichnen: Agent-Cards, MCP-Toollisten, Suche, Buchung und ein kompletter Dialog je Fachagent; ein zweiter Lauf liefert bis auf IDs und Zeitstempel dasselbe

## 2. Provider-Mocks zusammenlegen

- [x] 2.1 Modul `provider-mcp-mock` mit vier Profilen und aktuellen MCP-Aufrufen anlegen; der Mock-Test läuft für alle vier Profile grün, ohne Profil bricht der Start verständlich ab
- [x] 2.2 Antworten der vier Profile mit der Aufzeichnung vergleichen; es gibt keine Abweichung
- [x] 2.3 Die vier alten Mock-Module entfernen, `scripts/smoke-test.sh` und README anpassen (die Diagramme zeigen laufende Dienste, deren Namen gleich bleiben, und brauchen keine Änderung); die dokumentierten Startbefehle funktionieren

## 3. Fachagenten zusammenlegen

- [x] 3.1 Modul `specialist-agent-core` mit Dialoglogik, Anbieterabfrage, Persistenz und A2A-Endpunkt anlegen; der Dialogtest läuft für beide Fachgebiete grün
- [x] 3.2 Beide Dienste auf den Kern umstellen, ohne die Migrationsdateien zu ändern; ihre Vertragstests sind grün
- [x] 3.3 Agent-Cards und Dialoge beider Dienste mit der Aufzeichnung vergleichen; es gibt keine Abweichung außer IDs und Zeitstempeln
- [x] 3.4 Modulübersicht und Testbefehle im README anpassen; die dokumentierten Befehle laufen

## 4. Orchestrator bereinigen

- [x] 4.1 Veraltete MCP-Aufrufe im Orchestrator ersetzen; seine Tests sind grün und der Build meldet keine veralteten MCP-Aufrufe mehr

## 5. Gesamtsystem prüfen

- [x] 5.1 Alle Tests ausführen; sie sind grün und jeder heutige Testfall ist weiterhin abgedeckt
- [x] 5.2 `scripts/smoke-test.sh` mit Postgres und echtem LLM ausführen; Zahnarzt- und Augenarzttermin werden gebucht

## Workflow follow-up

- Change nach deiner Abnahme archivieren.
