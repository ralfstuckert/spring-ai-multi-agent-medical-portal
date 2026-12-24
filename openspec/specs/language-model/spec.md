# language-model Specification

## Purpose

Das Portal arbeitet mit Sprachmodellen verschiedener Anbieter. Wer es betreibt, wählt den Anbieter beim Start.

## Requirements

### Requirement: Anbieter wählen
Das Portal SHALL beim Start eine Wahl zwischen OpenAI und Claude annehmen und sie für den Orchestrator und alle Fachagenten verwenden. Ohne Angabe SHALL es OpenAI nutzen. Nachrichten der Patienten MUST NOT an den nicht gewählten Anbieter gehen.

#### Scenario: Ohne Angabe
- **WHEN** das Portal ohne Angabe eines Anbieters startet
- **THEN** nutzen Orchestrator und Fachagenten OpenAI

#### Scenario: Claude gewählt
- **WHEN** das Portal mit Claude als Anbieter startet und ein Patient "Morgen Zahnarzt in Berlin" schreibt
- **THEN** nutzen Orchestrator und Fachagent Claude
- **AND** an OpenAI geht keine Anfrage

### Requirement: Nur der nötige API-Key
Orchestrator und Fachagenten SHALL allein mit dem API-Key des gewählten Anbieters starten.

#### Scenario: Claude ohne Key für OpenAI
- **GIVEN** nur der Key für Claude ist gesetzt
- **WHEN** das Portal mit Claude startet
- **THEN** werden alle Dienste bereit

### Requirement: Gleicher Ablauf mit beiden Anbietern
Dieselben Nachrichten SHALL mit beiden Anbietern zum selben Fachagenten, zur selben Suche und zur selben Buchung führen. Texte, die das Sprachmodell selbst formuliert, etwa Rückfragen des Orchestrators, dürfen sich unterscheiden.

#### Scenario: Buchung mit Claude
- **GIVEN** das Portal läuft mit Claude
- **WHEN** ein Patient "Morgen Zahnarzt in Berlin" schreibt, einen Termin auswählt und zustimmt
- **THEN** ist derselbe Termin gebucht wie mit OpenAI

#### Scenario: Claude lehnt eine Antwort ab
- **GIVEN** das Portal läuft mit Claude und der Fachagent fragt nach dem Datum
- **WHEN** Claude die Auswertung der nächsten Nachricht ablehnt
- **THEN** bittet das System, die Nachricht noch einmal zu schicken
- **AND** die schon genannte Stadt bleibt erhalten
