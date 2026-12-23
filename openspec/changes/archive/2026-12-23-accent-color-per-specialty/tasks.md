# Tasks

## 1. Fachagenten

- [x] 1.1 Optionale Einstellung für den Farbton (0 bis 359, sonst Fehler beim Start) und Zusatzangabe an der Oberfläche, Werte für beide Agenten; Tests: Farbton in jedem Dialogschritt, Oberfläche ohne Einstellung, ungültiger Wert

## 2. App

- [x] 2.1 Farbton aus der Oberfläche lesen und prüfen; Test: gültig, fehlend, Text, außerhalb des Bereichs
- [x] 2.2 Akzentfarben mit `oklch()` aus dem Farbton ableiten; Test: Kontrast mindestens 4,5:1 für alle 360 Farbtöne in hell und dunkel, mit den Werten aus `index.html`

## 3. Gesamtsystem

- [x] 3.1 `mvn verify` und `scripts/smoke-test.sh` laufen durch
- [x] 3.2 Mit einer lokalen Testseite als Host prüfen (nicht committet): beide Fachgebiete in hell und dunkel, alle Schritte, neu laden, Wechsel des Farbtons in derselben App
- [x] 3.3 Claude Desktop: Zahnarzt- und danach Augenarzttermin in einem Chat (Durchlauf durch dich)
- [x] 3.4 `docs/a2ui-evaluation.md`: Weg der Farbe über `metadata.extensions` und Ergebnis des Durchlaufs
