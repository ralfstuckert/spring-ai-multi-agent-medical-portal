## ADDED Requirements

### Requirement: Klick als Nachricht über das Modell des Hosts
Ein Klick auf eine Schaltfläche der MCP App SHALL beim Host eine Nachricht im Namen des Patienten auslösen, deren Text der Fachagent an der Schaltfläche festlegt. Das Sprachmodell des Hosts führt den Dialog damit über `conversation_step` fort. Nach einem Klick MUST die Ansicht ihre Schaltflächen sperren.

#### Scenario: Option wählen
- **GIVEN** die App zeigt Suchergebnisse
- **WHEN** der Patient bei der zweiten Option auf „Wählen“ klickt
- **THEN** schickt die App dem Host die Nachricht „Ich wähle Option 2.“
- **AND** nimmt diese Ansicht keine weiteren Klicks an

#### Scenario: Schaltfläche trägt ihren Text
- **GIVEN** der Aufrufer hat A2UI angekündigt
- **WHEN** die Suche Optionen liefert
- **THEN** trägt jede Auswahl-Schaltfläche im Kontext ihrer Aktion den Text, den ein Klick schickt

### Requirement: Klick ohne Nachrichten des Hosts
Bietet der Host keine Nachrichten der App an oder lehnt er eine ab, SHALL die App den Text der Schaltfläche als Hinweis zum Abtippen zeigen und die Schaltflächen wieder freigeben.

#### Scenario: Host lehnt die Nachricht ab
- **WHEN** der Host die Nachricht mit einem Fehler beantwortet
- **THEN** zeigt die App den Text der Schaltfläche als Hinweis und nimmt wieder Klicks an

### Requirement: A2UI nur für den Nutzer bestimmt
Enthält ein Tool-Ergebnis des Portals eine A2UI-Oberfläche, SHALL die Ressource mit der Zielgruppe `user` gekennzeichnet sein, damit Hosts das rohe JSON aus dem Kontext des Sprachmodells lassen können.

#### Scenario: Ergebnis mit Oberfläche
- **GIVEN** der MCP-Client hat MCP Apps angekündigt
- **WHEN** er `conversation_step` mit "Morgen Zahnarzt in Berlin" aufruft
- **THEN** trägt die A2UI-Ressource im Ergebnis die Zielgruppe `user` und keine andere

## MODIFIED Requirements

### Requirement: Buchung per Klick im MCP-Host
Ein Patient SHALL in einem MCP-Host mit MCP Apps einen Termin nach seiner ersten Nachricht allein per Klick auswählen und buchen können. Das Sprachmodell des Hosts SHALL danach wissen, was gebucht ist.

#### Scenario: Termin in MCPJam buchen
- **WHEN** der Patient in MCPJam "Morgen Zahnarzt in Berlin" schreibt, eine Option anklickt und "Buchen" anklickt
- **THEN** zeigt die Oberfläche die Buchungsreferenz

#### Scenario: Neue Bitte nach Buchung per Klick
- **GIVEN** der Patient hat in MCPJam einen Zahnarzttermin per Klick gebucht
- **WHEN** er danach "Ich brauche außerdem einen Augenarzttermin" schreibt
- **THEN** zeigt das Modell Augenarzttermine und fragt nicht mehr nach einer Auswahl für den Zahnarzttermin

## REMOVED Requirements

### Requirement: Klicks über MCP
**Reason**: Ein Tool, das nur die App sieht, führt Klicks am Sprachmodell des Hosts vorbei. Das Modell kennt den Stand danach nicht und fragt nach schon getroffenen Entscheidungen.
**Migration**: Klicks gehen als Nachricht des Patienten über das Modell und `conversation_step`. Das Tool `conversation_action` entfällt.
