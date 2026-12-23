# Spec Delta

## ADDED Requirements

### Requirement: Fachgebiet an der Farbe erkennen
Ein Fachagent SHALL den Farbton seines Fachgebiets mit jeder Oberfläche mitsenden, sofern einer hinterlegt ist. Die Ansicht SHALL Schaltflächen und Icons in diesem Farbton zeigen, in heller und dunkler Darstellung. Schrift auf Schaltflächen und Icons MUST bei jedem Farbton einen Kontrast von mindestens 4,5:1 haben. Fehlt der Farbton oder ist er ungültig, SHALL die Ansicht ihre Standardfarbe verwenden.

#### Scenario: Zwei Fachgebiete in einem Chat
- **WHEN** der Patient erst einen Zahnarzt- und dann einen Augenarzttermin sucht
- **THEN** erscheint die Ansicht des Zahnarztes in Blaugrün und die des Augenarztes in Violett

#### Scenario: Farbe über alle Schritte
- **GIVEN** der Patient sieht die Suchergebnisse des Augenarztes in Violett
- **WHEN** er einen Termin vormerkt und bucht
- **THEN** bleibt die Ansicht in jedem Schritt violett, auch nach einem Chatwechsel

#### Scenario: Agent ohne Farbton
- **GIVEN** für einen Fachagenten ist kein Farbton hinterlegt
- **WHEN** er eine Oberfläche sendet
- **THEN** zeigt die Ansicht ihre Standardfarbe

#### Scenario: Ungültiger Farbton
- **WHEN** eine Oberfläche als Farbton einen Text oder eine Zahl außerhalb von 0 bis 359 enthält
- **THEN** zeigt die Ansicht ihre Standardfarbe
