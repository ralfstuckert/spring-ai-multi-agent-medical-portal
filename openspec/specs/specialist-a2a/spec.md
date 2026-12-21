# specialist-a2a Specification

## Purpose

Die Fachagenten bieten ihren Buchungsdialog über A2A 1.0 an: Ein Dialog ist ein A2A-Task, der bei jeder Rückfrage auf den Patienten wartet und mit der Buchung abgeschlossen wird.

## Requirements

### Requirement: Agent-Card nach A2A 1.0 anbieten
Jeder Fachagent SHALL unter `/.well-known/agent-card.json` eine Agent-Card nach A2A 1.0 anbieten, mit seinem Namen, seinen Skills für Suche und Buchung und einer HTTP+JSON-Schnittstelle.

#### Scenario: Agent-Card abrufen
- **WHEN** ein Client die Agent-Card des Zahnarzt-Agenten abruft
- **THEN** heißt der Agent `dentist-agent-service`
- **AND** die Card nennt die Skills `search_dentist_appointments` und `book_dentist_appointment`
- **AND** sie nennt eine Schnittstelle mit Transport HTTP+JSON und Protokollversion 1.0

### Requirement: Dialog als Task führen
Ein Fachagent SHALL eine Unterhaltung als A2A-Task führen. Jede Rückfrage an den Patienten MUST den Task in den Zustand `input-required` versetzen, mit einer Nachricht aus einem Text-Part und einem Daten-Part. Der Daten-Part MUST Phase, bekannte Fakten, angebotene Optionen und eine vorhandene Buchung enthalten.

#### Scenario: Erste Nachricht
- **WHEN** ein Client eine Nachricht mit der Kontext-ID `k1` und ohne Task-ID sendet
- **THEN** antwortet der Agent mit einem neuen Task im Kontext `k1`
- **AND** der Task steht auf `input-required`
- **AND** die Statusnachricht enthält die Rückfrage als Text und die Phase als Daten

#### Scenario: Antwort auf eine Rückfrage
- **GIVEN** ein Task steht auf `input-required`
- **WHEN** der Client eine Nachricht mit dessen Task-ID sendet
- **THEN** setzt der Agent denselben Task fort

#### Scenario: Unbekannte Task-ID
- **WHEN** ein Client eine Nachricht mit einer Task-ID sendet, die der Agent nicht kennt
- **THEN** antwortet der Agent mit einem A2A-Fehler und legt keinen Task an

### Requirement: Task nach der Buchung abschließen
Ein Fachagent SHALL den Task nach einer erfolgreichen Buchung abschließen und die Buchung als Artefakt mit Text-Part und Daten-Part zurückgeben.

#### Scenario: Buchung bestätigt
- **GIVEN** ein Termin ist vorgemerkt und der Task steht auf `input-required`
- **WHEN** der Client mit "ja" antwortet
- **THEN** steht der Task auf `completed`
- **AND** sein Artefakt enthält die Buchungsreferenz als Text und als Daten

### Requirement: Wartende Tasks überstehen einen Neustart
Ein Fachagent SHALL einen Task, der auf `input-required` steht, auch nach einem Neustart fortsetzen.

#### Scenario: Neustart vor der Bestätigung
- **GIVEN** ein Task wartet auf die Bestätigung einer vorgemerkten Option
- **WHEN** der Agent neu startet und der Client mit "ja" und der Task-ID antwortet
- **THEN** bucht der Agent die vorgemerkte Option und schließt den Task ab
