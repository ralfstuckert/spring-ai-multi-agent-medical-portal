# Tasks

## 1. Adresse und Dauer

- [x] 1.1 `RecommendationOption` und MCP-Schema um optionale Felder für Adresse und Dauer ergänzen; Test: ein Termin ohne die Felder lässt sich weiter lesen
- [x] 1.2 Vier Mock-Profile mit erfundener Adresse und Dauer je Praxis; der Integrationstest prüft beide Felder und die Stadt in der Adresse

## 2. Kalendereintrag und QR-Code

- [x] 2.1 Kalendereintrag aus Termin und Referenz erzeugen; Tests: Winter- und Sommerzeit, Ende, Sonderzeichen, fehlende Dauer, unlesbarer Beginn
- [x] 2.2 QR-Code als SVG in einer `data:`-Adresse mit ZXing `core`; Test: das Muster aus dem SVG zurücklesen, auch für die längste Praxis der Mocks

## 3. Buchungsansicht

- [x] 3.1 Buchungskarte mit Praxis, Zeit, Adresse, Referenz, QR-Code, Hinweis und Alternativtext; Tests: mit QR-Code, ohne Dauer, keine Schaltflächen, Antwort ohne A2UI unverändert
- [x] 3.2 `README.md`: Schritt mit dem QR-Code in „Demo vorführen“; `docs/a2ui-evaluation.md`: Ergebnis des Versuchs zu Download und QR-Code und die gemessene Größe der Oberfläche

## 4. Gesamtsystem

- [x] 4.1 `mvn verify` und `scripts/smoke-test.sh` laufen durch
- [x] 4.2 Mit einer lokalen Testseite als Host prüfen (nicht committet): buchen, QR-Code aus dem Bildschirmfoto zurücklesen, neu laden, dunkle Darstellung
- [x] 4.3 Claude Desktop: buchen, QR-Code mit dem Handy scannen, Chat wechseln und zurück (Durchlauf durch dich, Ergebnis in `docs/a2ui-evaluation.md`)
