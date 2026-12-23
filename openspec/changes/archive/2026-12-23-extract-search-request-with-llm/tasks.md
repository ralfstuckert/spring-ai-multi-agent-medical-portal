# Tasks

## 1. Erkennung

- [x] 1.1 OpenAI-Starter in `specialist-agent-core`, Modell und API-Key in der Konfiguration beider Fachagenten; geprüft: beide Dienste starten mit und ohne `OPENAI_API_KEY`
- [x] 1.2 Schnittstelle und Umsetzung mit Sprachmodell, heutiges Datum aus einer `Clock`, Zeitgrenze; Tests mit nachgestelltem Modell: beide Angaben, eine Angabe, keine, unlesbares Datum, unlesbare Antwort, Fehler, Zeitüberschreitung

## 2. Dialog

- [x] 2.1 Erkennung in den Graph einbauen, alte Muster entfernen; Tests: Aufruf nur bei fehlenden Angaben, neue Angabe ersetzt die alte, „Berlin“ als Antwort auf die Rückfrage
- [x] 2.2 Rückfrage bei vergangenem Datum und bei Ausfall des Modells; Tests: Stadt bleibt erhalten, erneutes Senden sucht, Auswahl und Buchung laufen bei ausgefallenem Modell
- [x] 2.3 Tests von Kern und beiden Diensten auf eine feste Erkennung umstellen; `mvn verify` läuft ohne API-Key durch
- [x] 2.4 Meldung zum fehlenden API-Key in `scripts/demo-stack.sh` und Hinweis im `README.md` anpassen; geprüft: Start ohne Schlüssel zeigt die neue Meldung

## 3. Gesamtsystem

- [x] 3.1 Alle Sätze aus der Spec dreimal gegen das echte Modell, direkt am Fachagenten; Ergebnis je Satz festhalten
- [x] 3.2 `scripts/smoke-test.sh` läuft durch
- [x] 3.3 Zeit bis zur Terminliste vor und nach dem Umbau messen, je fünf Suchen, Ergebnis festhalten
- [x] 3.4 Auf der lokalen Testseite mit dem Beispielsatz aus dem README: Ansicht zeigt „Praxis Mitte Berlin“, Klick und Buchung funktionieren
- [x] 3.5 Claude Desktop: Beispielsatz aus dem README, buchen, danach Augenarzttermin (Durchlauf durch dich)

Ergebnisse vom 23.12.2026:
- 3.1: Alle 11 Beispiele stimmten in 3 von 3 Durchläufen, Datum der Prüfung wie in der Spec.
- 3.3: Zeit bis zur Terminliste über REST im Median 2,8 s vorher (2,6 bis 3,0 s) und 4,1 s nachher (3,7 bis 5,5 s).
- 2.3: Auch der Testkontext des Orchestrators brauchte bisher einen API-Key. Er hat jetzt wie die Fachagenten einen Platzhalter.
