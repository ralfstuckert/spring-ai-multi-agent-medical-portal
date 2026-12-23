# Spec Delta

## ADDED Requirements

### Requirement: Fachgebiet am Icon erkennen
Die Oberfläche eines Fachagenten SHALL in jedem Dialogschritt neben der Überschrift das Icon seines Fachgebiets zeigen: einen Zahn beim Zahnarzt, ein Auge beim Augenarzt. Das Icon SHALL einen Alternativtext mit dem Fachgebiet haben. Es MUST ohne Nachladen aus dem Netz sichtbar sein. Ist für einen Agenten kein Icon hinterlegt, SHALL die Oberfläche ohne Icon erscheinen.

#### Scenario: Wechsel vom Zahnarzt zum Augenarzt
- **GIVEN** der Patient hat in der Ansicht einen Zahnarzttermin gebucht und sieht dort den Zahn
- **WHEN** er danach einen Augenarzttermin sucht
- **THEN** zeigt die neue Ansicht das Auge
- **AND** die Ansicht der Zahnarztbuchung zeigt weiter den Zahn

#### Scenario: Agent ohne Icon
- **GIVEN** für einen Fachagenten ist kein Icon hinterlegt
- **WHEN** er eine Oberfläche sendet
- **THEN** enthält sie die Überschrift ohne Icon

### Requirement: Kurze Überschrift beim Vormerken
Merkt das System einen Termin vor, SHALL die Oberfläche als Überschrift eine kurze Frage zeigen, ohne Options-ID und ohne den vollständigen Antworttext. Antwortet das System in dieser Phase mit einer Rückfrage oder einem Hinweis, SHALL die Überschrift diesen Text zeigen. Der Antworttext für Modell und Clients ohne Oberfläche MUST unverändert bleiben.

#### Scenario: Termin vorgemerkt
- **GIVEN** der Aufrufer hat A2UI angekündigt
- **WHEN** er einen Termin auswählt
- **THEN** lautet die Überschrift "Passt dieser Termin?"
- **AND** der Antworttext nennt weiterhin Options-ID, Praxis und Zeit

#### Scenario: Gewünschte Zeit nicht frei
- **GIVEN** ein Termin ist vorgemerkt
- **WHEN** der Patient eine Zeit nennt, die nicht frei ist
- **THEN** sagt die Überschrift, dass zu dieser Zeit kein Termin frei ist

### Requirement: Darstellung folgt dem Host
Nennt der Host eine helle oder dunkle Darstellung, SHALL die Ansicht sie beim Laden und bei jeder Änderung übernehmen. Nennt er keine, SHALL die Einstellung des Betriebssystems gelten. Texte und Schaltflächen MUST in beiden Darstellungen lesbar sein.

#### Scenario: Host in dunkler Darstellung
- **GIVEN** der Host nennt die dunkle Darstellung, das Betriebssystem steht auf hell
- **WHEN** die Ansicht lädt
- **THEN** erscheint sie dunkel

#### Scenario: Host ohne Angabe
- **GIVEN** der Host nennt keine Darstellung
- **WHEN** die Ansicht lädt
- **THEN** folgt sie dem Betriebssystem

### Requirement: Texte der Anbieter nur als Text anzeigen
Die Ansicht SHALL Texte aus einer Oberfläche als Text anzeigen. HTML in Namen oder Beschreibungen MUST NOT ausgeführt oder als Markup dargestellt werden.

#### Scenario: HTML im Praxisnamen
- **WHEN** eine Oberfläche einen Praxisnamen mit HTML-Markup enthält
- **THEN** zeigt die Ansicht das Markup wörtlich an
