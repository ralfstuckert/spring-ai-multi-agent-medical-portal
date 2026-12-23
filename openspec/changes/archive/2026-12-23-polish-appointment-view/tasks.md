# Tasks

## 1. Oberfläche der Agenten

- [x] 1.1 Optionale Einstellung für das Icon des Fachgebiets, Zahn und Auge in der Konfiguration der beiden Agenten; Tests: Icon mit Alternativtext in jedem Dialogschritt, Ansicht ohne Einstellung
- [x] 1.2 Überschrift „Passt dieser Termin?“ beim Vormerken; Tests: Antworttext unverändert, Rückfrage in derselben Phase behält ihren Text
- [x] 1.3 Überschriften und Praxisnamen als Markdown-Überschrift, Icons für Zeit, Ort und Buchung; Tests: Komponenten je Dialogschritt

## 2. App

- [x] 2.1 Übersetzer für Überschriften mit Maskierung von HTML; Test: Überschrift, normaler Text und Markup im Praxisnamen
- [x] 2.2 Farbschema und Abstände für hell und dunkel; Kontrast von Text und Schaltflächen rechnerisch prüfen (mindestens 4,5:1)
- [x] 2.3 Hell oder dunkel vom Host übernehmen, beim Laden und bei Änderung; Prüfung auf der Testseite mit hellem, dunklem und fehlendem `theme`

## 3. Gesamtsystem

- [x] 3.1 `mvn verify` und `scripts/smoke-test.sh` laufen durch
- [x] 3.2 Mit einer lokalen Testseite als Host prüfen (nicht committet): alle Dialogschritte für beide Fachgebiete in hell und dunkel, QR-Code aus dem Bildschirmfoto zurücklesen, keine CSP-Funde
- [x] 3.3 Claude Desktop: Zahnarzt- und danach Augenarzttermin buchen, hell und dunkel (Durchlauf durch dich)
- [x] 3.4 `docs/a2ui-evaluation.md`: Renderer-Eigenheiten zu Icons, Überschriften und Hell/Dunkel ergänzen, Ergebnis des Durchlaufs eintragen
