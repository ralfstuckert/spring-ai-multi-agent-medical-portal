# Design

## Context

Motivation: siehe proposal.md.

Ein Probelauf in einer separaten Kopie hat die nötigen Änderungen ermittelt. Mit ihnen liefen alle 16 bestehenden Tests auf den Zielversionen. Diese Tests verwenden H2 statt Postgres und kein echtes LLM.

## Goals / Non-Goals

**Goals:**

- Kleinstmögliche Änderung, damit sich Fehler eindeutig dem Upgrade zuordnen lassen
- Nachweis mit echtem Postgres und echtem LLM

**Non-Goals:**

- Code aufräumen oder umbauen
- Veraltete, aber noch funktionierende MCP-Aufrufe ersetzen

## Decisions

### Direkt auf Spring AI 2.1.1
Ein Zwischenschritt über 2.0.x brächte keinen Vorteil, denn der Probelauf zeigte nur eine inkompatible Codestelle. Spring AI 2.1 verlangt Spring Boot 4.2, daher werden beide zusammen angehoben.

### Kotlin-Version weiter von Spring Boot verwalten lassen
Damit kommt Kotlin 2.4.21, dieselbe Version, die Spring AI Agent verwendet. Eine eigene Vorgabe von Kotlin 2.5 wäre neuer, aber ein unnötiges Risiko.

### Veraltete MCP-Aufrufe vorerst behalten
Sie erzeugen Compiler-Warnungen, funktionieren aber. Die meisten liegen in den vier fast gleichen Provider-Mocks, die in der nächsten Phase zusammengelegt werden. Dann ist die Bereinigung nur einmal nötig.

### Fehlertest vor dem Upgrade schreiben
Die MCP-Fehlerantwort ist die einzige Codestelle, die angepasst werden muss, und bisher ungetestet. Der Test läuft zuerst auf den alten Versionen und belegt so, dass das Verhalten gleich bleibt.

### Anbieter in virtuellen Threads abfragen
Die Fachagenten fragen ihre Anbieter parallel ab, bisher im gemeinsamen Thread-Pool von Java. Dessen Threads sehen in einem ausführbaren JAR die eingebetteten Bibliotheken nicht, daher findet der MCP-Client seinen JSON-Mapper nicht. Virtuelle Threads übernehmen den Class Loader des aufrufenden Threads und lösen das Problem ohne eigenen Thread-Pool.

Alternative: den Class Loader bei jeder Abfrage von Hand setzen. Das wäre mehr Code und leicht zu vergessen.

### Maven Central nur beim Aufruf angeben
Der konfigurierte Firmen-Mirror ist nicht immer erreichbar. Für diese Umsetzung wird Maven Central über eine separate Settings-Datei gewählt, beim Smoke-Test über `MAVEN_ARGS`. Projekt und globale Maven-Settings bleiben unverändert.

## Risks / Trade-offs

- [Unit-Tests erkennen den JAR-Fehler nicht, weil sie die Anbieter ersetzen] → Der Smoke-Test startet die echten JARs und sichert den Fall ab.
- [Neue Flyway-Version verhält sich mit Postgres anders als mit H2] → Der Smoke-Test legt eine frische Postgres-Datenbank an und migriert sie. Bestehende lokale Datenbanken deckt er nicht ab.
- [Der neue OpenAI-Starter verhält sich anders als der alte] → Der Smoke-Test ruft das echte Modell auf. Dabei entstehen geringe Kosten.
- [Das LLM antwortet nicht immer gleich] → Schlägt das Routing fehl, werden zuerst die Logs geprüft. Ein Fehlschlag wird nicht einfach durch Wiederholen übergangen.

## Migration Plan

Das Datenbankschema ändert sich nicht. Zum Zurückrollen genügt es, den Commit zurückzunehmen.
