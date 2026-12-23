# Design

## Context

Motivation: siehe proposal.md, Why.

- `createSurface` hat in A2UI 1.0 kein Feld für Farben, erlaubt aber Zusatzangaben unter `metadata.extensions`. Schlüssel müssen einfache Bezeichner sein, der Vorsatz `a2ui_` ist reserviert.
- Der Orchestrator reicht die Oberfläche unverändert an die App weiter und speichert sie so. Die Farbe übersteht damit auch einen Chatwechsel.
- Die App setzt ihr Farbschema über CSS-Variablen an der Wurzel der Seite. Je Ansicht läuft eine eigene App mit genau einer Oberfläche.

## Goals / Non-Goals

**Goals:**
- Die App kennt weiterhin keine Fachgebiete. Ein neuer Agent bringt Icon und Farbton mit.
- Jeder Farbton ergibt lesbare Schrift, in hell und dunkel.

**Non-Goals:**
- Mehrere Farben je Agent.

## Decisions

**Der Agent schickt nur einen Farbton.** Als Zahl von 0 bis 359 unter `metadata.extensions.portalAccentHue`. Verworfen:
- **Eine fertige Farbe:** Sie bräuchte je einen Wert für hell und dunkel, und ein zu heller Ton machte Schrift unlesbar.
- **Farbe in der App je Agent nachschlagen:** Dann müsste die App die Fachgebiete kennen.
- **`theme.primaryColor` aus A2UI 0.9:** In 1.0 entfallen, der Renderer verwirft es.

**Die App leitet alle Akzentfarben mit `oklch()` ab.** Helligkeit und Sättigung sind je Rolle fest, nur der Farbton wechselt. In `oklch` wirken gleiche Helligkeitswerte bei jedem Farbton ähnlich hell, deshalb bleibt der Kontrast stabil. Eine Vorabrechnung über alle 360 Farbtöne ergab für Schaltflächen und Icons mindestens 4,5:1; ein Test in der App sichert die endgültigen Werte. Die Browser, die `light-dark()` kennen, können auch `oklch()`. Texte, Karten und Rahmen der Karten bleiben neutral.

**Die App setzt den Farbton an der Wurzel der Seite.** Die abgeleiteten Farben sind dort definiert und würden einen Wert weiter innen nicht übernehmen. Fehlt der Farbton oder ist er keine Zahl im Bereich, entfernt die App ihn wieder, und es gilt das Blaugrün. Der Wert wird als Zahl geprüft und nie als Text in CSS übernommen.

**Zahnarzt 185 (Blaugrün), Augenarzt 295 (Violett).** Blau läge zu nah am Blaugrün, Rot und Orange wirken wie Warnungen.

## Risks / Trade-offs

- [Das Blaugrün des Zahnarztes weicht durch die Ableitung leicht vom heutigen ab] → Vergleich auf der Testseite; die Werte werden daran angeglichen.
- [Andere A2UI-Renderer kennen die Zusatzangabe nicht] → Sie ignorieren sie, das Icon unterscheidet weiter.
- [Farbfehlsichtige sehen weniger Unterschied] → Farbe ist nur zusätzlich, Icon und Text bleiben.
