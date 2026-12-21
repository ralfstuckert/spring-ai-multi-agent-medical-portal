# Design

## Context

Motivation: siehe proposal.md.

Lässt man die Fachgebietsnamen außer Acht, unterscheiden sich die Fachagenten nur in den Adressen und Namen ihrer Anbieter. Die Mocks unterscheiden sich in Testdaten, Tool-Namen, Texten und Port.

## Goals / Non-Goals

**Goals:**

- Ein Fachgebiet wird durch Konfiguration beschrieben, nicht durch kopierten Code
- Der Nachweis, dass sich nach außen nichts ändert, beruht auf einem direkten Vergleich

**Non-Goals:**

- Allgemeines Framework für beliebige Fachagenten
- Vorgriff auf Graphen oder A2A 1.0 aus den nächsten Phasen

## Decisions

### Gemeinsamer Kern und zwei kleine Dienste
Die Dienste binden den Kern ausdrücklich über `@Import` ein. So bleiben zwei Agenten im Projekt sichtbar und können sich später unterschiedlich entwickeln.

Alternative: ein Dienst mit zwei Profilen. Das wäre etwas weniger Code, aber die Demo würde ihre getrennten Agenten nicht mehr zeigen.

### Fachgebiet über `app.specialist` beschreiben
Die Konfiguration nennt Agentenname, Fachgebiet, deutsche Bezeichnungen für Texte, Datenbankschema und eine Liste von Anbietern mit ID, Name und Adresse. Die Tool-Namen folgen aus dem Fachgebiet, zum Beispiel `search_dentist_appointments`. Fehlt eine Pflichtangabe, startet der Dienst nicht.

### Ein MCP-Client je konfiguriertem Anbieter
Bisher gibt es je Anbieter eine eigene Klasse. Künftig erzeugt eine Klasse die Clients aus der Anbieterliste. Ein weiterer Anbieter braucht damit nur Konfiguration.

### Migrationen bleiben in den Diensten
Die SQL-Dateien werden nicht verändert oder verschoben. So bleiben ihre Flyway-Prüfsummen gültig, und bestehende Datenbanken funktionieren weiter. Der Kern erhält den Schemanamen aus der Konfiguration. Weil er in SQL eingesetzt wird, sind nur Kleinbuchstaben und Unterstriche erlaubt.

### Ein Mock mit vier Profilen
Die Profile heißen `dentist-a`, `dentist-b`, `ophthalmologist-a` und `ophthalmologist-b`. Sie enthalten Port, Servername und Testdaten. Ohne Profil bricht der Start mit einer verständlichen Meldung ab.

### MCP-Hilfsfunktionen nicht zwischen Orchestrator und Mock teilen
Beide haben ähnliche Hilfsfunktionen. Sie zu teilen, würde `shared-kernel` vom MCP-SDK abhängig machen, obwohl nicht alle Nutzer des Moduls es brauchen.

## Risks / Trade-offs

- [Beim Zusammenlegen ändert sich unbemerkt ein Text oder Testwert] → Vor dem Umbau werden Agent-Cards, MCP-Toollisten, Suchergebnisse, Buchungen und Dialogantworten aufgezeichnet und danach verglichen.
- [Tests fallen beim Verschieben weg] → Jeder heutige Testfall läuft weiterhin für beide Fachgebiete und alle vier Anbieter.
- [Die Fachgebiete entwickeln sich später auseinander] → Jeder Dienst kann eigene Beans ergänzen.

## Migration Plan

Eigene Konfigurationen mit `app.dentist.*` oder `app.ophthalmologist.*` müssen umbenannt werden. Das Datenbankschema ändert sich nicht. Zum Zurückrollen genügt es, den Commit zurückzunehmen.
