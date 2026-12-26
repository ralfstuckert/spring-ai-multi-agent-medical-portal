# Spec Delta

## ADDED Requirements

### Requirement: Fachagenten zur Laufzeit finden
Das System SHALL bei jeder Nachricht die gerade angemeldeten Fachagenten berücksichtigen. Ein neu angemeldeter Agent SHALL ohne Neustart und ohne geänderte Konfiguration des Portals nutzbar sein.

#### Scenario: Augenarzt kommt dazu
- **GIVEN** nur der Zahnarzt-Agent ist angemeldet und der Patient hat auf "Ich brauche morgen einen Augenarzttermin in Berlin" erfahren, dass das gerade nicht geht
- **WHEN** der Augenarzt-Agent startet und der Patient den Wunsch in derselben Unterhaltung wiederholt
- **THEN** nennt die Antwort den Augenarzt-Agenten als `route`

#### Scenario: Augenarzt fällt weg
- **GIVEN** beide Fachagenten sind angemeldet
- **WHEN** der Augenarzt-Agent beendet wird und der Patient nach einem Augenarzttermin fragt
- **THEN** sagt das System, dass das gerade nicht geht, und nennt Zahnarzttermine als Möglichkeit

### Requirement: Antwort ohne Fachagenten
Ist kein Fachagent angemeldet, SHALL das System dem Patienten sagen, dass es gerade nicht helfen kann und er es später noch einmal versuchen soll. Der Stand der Unterhaltung MUST erhalten bleiben, auch ein begonnener Dialog.

#### Scenario: Niemand angemeldet
- **GIVEN** ein Termin ist vorgemerkt und danach ist kein Fachagent mehr angemeldet
- **WHEN** der Patient "ja" schreibt
- **THEN** bittet die Antwort ihn, es später noch einmal zu versuchen
- **AND** nichts ist gebucht
- **AND** ist der Fachagent wieder angemeldet, bucht ein erneutes "ja" den Termin

### Requirement: Ausfall der Registry überbrücken
Ist die Registry nicht erreichbar, SHALL das System mit den zuletzt bekannten Fachagenten weiterarbeiten.

#### Scenario: Registry fällt während der Unterhaltung aus
- **GIVEN** der Patient hat Zahnarzttermine zur Auswahl bekommen
- **WHEN** die Registry ausfällt und der Patient einen Termin auswählt
- **THEN** antwortet der Zahnarzt-Agent wie gewohnt

## MODIFIED Requirements

### Requirement: Nachricht an passenden Fachagenten leiten
Das System SHALL jede Nachricht entweder an genau einen passenden angemeldeten Fachagenten leiten oder selbst antworten: mit einer Rückfrage, wenn das Anliegen unklar ist, und mit dem, wobei es helfen kann, wenn kein angemeldeter Fachagent passt.

#### Scenario: Eindeutiges Anliegen
- **WHEN** der Patient "Ich brauche morgen einen Zahnarzttermin in Berlin" sendet
- **THEN** nennt die Antwort den Zahnarzt-Agenten als `route`

#### Scenario: Unklares Anliegen
- **WHEN** kein Fachagent eindeutig zuständig ist
- **THEN** antwortet das System mit einer Rückfrage

#### Scenario: Kein Fachagent passt
- **WHEN** der Patient einen Termin für ein Fachgebiet möchte, für das kein Fachagent angemeldet ist
- **THEN** sagt das System, dass das gerade nicht geht und wobei es helfen kann
- **AND** leitet die Nachricht nicht weiter
