# Design

## Context

Motivation: siehe proposal.md, Why.

- `SpecialistAgentService.enrichWith` sucht mit drei Mustern nach Stadt und Datum. Es läuft im Knoten `erfassen`, also bei jeder Nachricht, übernimmt aber nur Werte, die noch fehlen.
- Das Muster für die Stadt beginnt mit „in“ ohne Wortgrenze und trifft deshalb das Ende von „Termin“. Es endet erst an einem Zeichen, das weder Buchstabe noch Leerzeichen ist. „Übermorgen“ gilt als „morgen“, weil nur nach der Zeichenfolge gesucht wird.
- Ein Sprachmodell nutzt bisher nur der Orchestrator, für die Wahl des Fachagenten (`LlmConversationAgentRouter` mit `ChatClient` und strukturierter Ausgabe, Modell `gpt-5-mini`). Die Nachricht gibt er wörtlich weiter.
- Der Umbau auf den Graph hat die Stadterkennung bewusst nicht angefasst und als bekannte Eigenheit notiert.

## Goals / Non-Goals

**Goals:**
- Das Modell liefert nur Daten. Ablauf, Texte und Buchung bleiben im Graph.
- Tests des Dialogs laufen weiter ohne Netz und ohne API-Key.

**Non-Goals:**
- Den Graph in einen Modell-Agenten umbauen, der selbst Tools wählt.
- `AppointmentSelection` ändern.

## Decisions

**Der Fachagent fragt das Modell, nicht der Orchestrator.** Welche Angaben eine Suche braucht, weiß nur der Fachagent. Verworfen: Stadt und Datum beim Routing gleich mit auslesen. Das sparte einen Aufruf, aber der Orchestrator müsste die Fachagenten kennen, und direkte A2A-Aufrufer hätten nichts davon.

**Aufruf nur, solange Stadt oder Datum fehlt.** Nach der Suche stehen beide fest. Auswahl, Bestätigung und Klicks lösen deshalb keinen Aufruf aus und bleiben so schnell und vorhersagbar wie heute. Die erste Nachricht kostet zwei Aufrufe statt einem: Routing und Angaben.

**Kleine Schnittstelle, eine Umsetzung mit `ChatClient`.** `SearchRequestReader` nimmt Nachricht, bekannte Angaben und heutiges Datum und gibt Stadt und Datum zurück, beide dürfen fehlen. Tests setzen eine feste Umsetzung ein. Aufbau und strukturierte Ausgabe folgen dem Router im Orchestrator.

**Das Modell bekommt heutiges Datum mit Wochentag und die bekannten Angaben.** So kann es „am Freitag“ umrechnen und „Berlin“ als Antwort auf die Rückfrage deuten. Der Prompt verlangt, nur Genanntes zu liefern und bei Zeiträumen wie „nächste Woche“ kein Datum. Das heutige Datum kommt aus einer `Clock`, damit Tests es festlegen können.

**Der Code prüft das Ergebnis.** Das Datum muss als ISO-Datum lesbar sein, sonst gilt die Antwort als unlesbar. Liegt es in der Vergangenheit, fragt der Agent neu, die Stadt behält er. Eine leere Stadt gilt als nicht genannt. Eine neue Angabe ersetzt die bekannte, eine fehlende lässt sie stehen.

**Kein Rückfall auf die alten Muster.** Fällt das Modell aus, bittet der Agent um Wiederholung, und der Task wartet weiter. Zwei Erkennungen lieferten je nach Lage verschiedene Ergebnisse, und die Fehler der alten kämen gerade dann zurück. Ohne Modell käme eine Nachricht ohnehin nicht durch das Routing. Die Muster entfallen.

**Zeitgrenze für den Aufruf.** Der Aufruf endet nach höchstens 20 Sekunden einschließlich Wiederholungen. Damit antwortet der Agent deutlich vor den 60 Sekunden, die der A2A-Client auf einen laufenden Task wartet.

**Dasselbe Modell wie im Orchestrator.** `gpt-5-mini` mit `OPENAI_API_KEY`, in der `application.yml` jedes Dienstes änderbar. Der Schlüssel hat wie im Orchestrator den Vorgabewert `disabled`: Der Dienst startet auch ohne ihn und bittet dann bei jeder Suche um Wiederholung.

## Risks / Trade-offs

- [Das Modell erfindet oder verwechselt eine Angabe] → Die Ansicht nennt Stadt und Datum vor jeder Buchung, und gebucht wird nur nach Bestätigung. Ein fester Satz von Beispielen läuft mehrmals gegen das echte Modell.
- [Eine Nachricht versucht, das Modell umzulenken] → Es hat keine Tools und liefert nur zwei Felder. Schlimmstenfalls startet eine Suche mit falscher Stadt.
- [Die erste Antwort dauert länger] → Zeit bis zur Terminliste vor und nach dem Umbau messen und festhalten.
- [Antworten des Modells schwanken] → Der Smoke-Test nutzt weiter klare Sätze. Die Beispiele sind eine eigene Prüfung, nicht Teil von `mvn test`.
- [Direkte Tests der Fachagenten brauchen einen API-Key] → README nennt es.

## Migration Plan

Keine Änderung an der Datenbank. Wartende Dialoge laufen weiter, weil Stadt und Datum im selben Format gespeichert bleiben. Zurück geht es mit dem vorherigen Stand des Codes.
