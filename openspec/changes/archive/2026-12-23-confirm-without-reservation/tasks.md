# Tasks

## 1. Erkennung

- [x] 1.1 Vorbehalt in einer Zustimmung erkennen; Tests: jedes Wort der Liste, „ja doch“ bleibt Zustimmung, Wörter nur als Ganzes
- [x] 1.2 Tagesangaben mit dem vorgemerkten Termin vergleichen; Tests mit festem heutigem Datum: Datum mit und ohne Jahr, Monat, Wochentag, „heute“, „morgen“, „übermorgen“, jeweils passend und abweichend, „Guten Morgen, ja“, unlesbarer Beginn

## 2. Dialog

- [x] 2.1 Rückfrage statt Buchung, Termin bleibt vorgemerkt; Tests: „ja, aber lieber im Januar“ und danach „ja“, „ja, aber lieber 15:20“ wechselt weiterhin, alle bisherigen Zustimmungen buchen

## 3. Gesamtsystem

- [x] 3.1 `mvn verify` und `scripts/smoke-test.sh` laufen durch
- [x] 3.2 Am laufenden Stack: „ja, aber lieber im Januar“ bucht nicht, die Ansicht zeigt die Rückfrage mit „Termin buchen“, ein Klick darauf bucht
