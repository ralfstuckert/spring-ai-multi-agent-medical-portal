# Design

## Context

Motivation: siehe proposal.md, Why. Was A2UI 1.0 und der Renderer hergeben:

- **Icons:** Der Basis-Katalog kennt rund 60 Namen, darunter keinen Zahn. Der Renderer zeichnet sie mit der Schriftart „Material Icons“, die die App nicht enthält; statt des Icons stünde dort das Wort. Alternativ nimmt `Icon` einen eigenen SVG-Pfad im Raster 24 × 24, ganz ohne Schriftart.
- **Überschriften:** `Text` hat nur `body` und `caption`. Überschriften sind als Markdown vorgesehen, brauchen aber einen Übersetzer, den die App dem Renderer übergibt. Bisher fehlt er.
- **Farben:** Der Renderer liest CSS-Variablen `--a2ui-*`, auch durch das Shadow DOM hindurch. Ein eigenes Feld für Farben hat `createSurface` in 1.0 nicht; möglich wären Zusatzangaben in `metadata.extensions`.
- **Hell und Dunkel:** Die Ansicht folgt heute der Einstellung des Betriebssystems, nicht der des Hosts. Das SDK der MCP Apps liefert die Einstellung des Hosts als `theme`, sofern der Host sie nennt. Ob Claude Desktop das tut, ist nicht geprüft.

## Goals / Non-Goals

**Goals:**
- Der Agent beschreibt weiter, was zu sehen ist, die App nur, wie es aussieht. Die App kennt keine Fachgebiete.
- Alles bleibt in der einen HTML-Datei, nichts wird nachgeladen.

**Non-Goals:**
- Neue Komponenten außerhalb des Basis-Katalogs.
- Farben und Schriften des Hosts im Detail übernehmen.

## Decisions

**Alle Icons sind SVG-Pfade.** Das gilt auch für Zeit, Ort und Buchung, die es als Namen gäbe. Die Schriftart einzubetten würde die App vergrößern und den Zahn trotzdem nicht liefern. Die Pfade stammen aus freien Sammlungen unter Apache-Lizenz (Material Icons, Material Design Icons); Herkunft und Lizenz stehen neben den Pfaden im Code.

**Das Icon des Fachgebiets steht in der Konfiguration des Agenten.** `specialist-agent-core` kennt nur `specialty` und `doctor-label` aus der Konfiguration. Ein neuer Agent bringt so sein Icon mit, ohne dass der gemeinsame Code oder die App sich ändern. Fehlt die Einstellung, erscheint die Ansicht ohne Icon. Der Alternativtext ist das `doctor-label`. Die übrigen Icons sind Zierde und werden Screenreadern nicht vorgelesen.

**Icon in jeder Ansicht neben der Überschrift.** Verworfen: ein Icon auf jeder Praxiskarte. Alle Karten einer Ansicht gehören zum selben Fachgebiet, dort würde es nichts unterscheiden.

**Eigene Überschrift nur beim Vormerken.** Der Agent merkt sich zu dieser Antwort eine Überschrift für die Ansicht. Rückfragen in derselben Phase, etwa „Um 16:45 ist kein Termin frei …“, behalten ihren Text, denn sie sagen etwas Neues. Der Antworttext bleibt, weil Modell und Smoke-Test ihn lesen.

**Überschriften als Markdown mit kleinem Übersetzer in der App.** Der Agent schreibt `### …`. Die App maskiert den Text und macht nur aus diesem Anfang eine Überschrift; alles andere bleibt Text wie heute. `@a2ui/markdown-it` könnte mehr, bringt aber zwei weitere Bibliotheken mit. Die Maskierung ist Pflicht, denn der Renderer fügt das Ergebnis als HTML ein, und Praxisnamen kommen von Anbietern.

**Farbschema über CSS-Variablen in `index.html`.** Ein ruhiges Blaugrün als Akzentfarbe, je Variable ein Wert für hell und dunkel mit `light-dark()`. Text und Schaltflächen erreichen einen Kontrast von mindestens 4,5:1. Der QR-Code behält seinen weißen Grund.

**Hell und Dunkel vom Host.** Nennt der Host `theme`, übernimmt die App es beim Start und bei jeder Änderung. Sonst gilt wie bisher das Betriebssystem.

## Risks / Trade-offs

- [Claude Desktop nennt kein `theme`] → Rückfall auf das Betriebssystem, wie heute. Der Durchlauf zeigt es.
- [Andere A2UI-Renderer zeigen `###` wörtlich] → Markdown in `Text` ist Teil der Spezifikation. Im Portal rendert nur die eigene App.
- [Icons wirken in 24 Pixeln undeutlich] → Prüfung in Hell und Dunkel auf der Testseite und in Claude Desktop.
