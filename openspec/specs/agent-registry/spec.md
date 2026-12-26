# agent-registry Specification

## Purpose

Fachagenten melden sich zur Laufzeit an und ab. Das Verzeichnis zeigt, welche Agenten gerade erreichbar sind, sodass niemand ihre Adressen vorab kennen muss.

## Requirements

### Requirement: Agent anmelden
Die Registry SHALL unter `POST /v1/agents` eine Anmeldung mit ID, Agent-Card und Gültigkeitsdauer annehmen und mit Status 201 und einem Token antworten. Das Token SHALL nur in dieser Antwort stehen.

#### Scenario: Erste Anmeldung
- **WHEN** ein Agent sich mit ID, Agent-Card und einer Gültigkeit von 15 Sekunden anmeldet
- **THEN** antwortet die Registry mit Status 201 und einem Token
- **AND** der Agent steht sofort im Verzeichnis

#### Scenario: Neustart ohne Abmeldung
- **GIVEN** ein Agent ist abgestürzt und noch angemeldet
- **WHEN** er neu startet und sich mit derselben ID anmeldet
- **THEN** ersetzt die neue Anmeldung die alte
- **AND** das alte Token gilt nicht mehr

### Requirement: Ungültige Anmeldung ablehnen
Die Registry MUST eine Anmeldung mit Status 400 und einer Begründung ablehnen, wenn die ID ungültig ist, der Agent-Card Name oder Adresse fehlen oder die Gültigkeit nicht zwischen 10 und 3600 Sekunden liegt.

#### Scenario: Card ohne Adresse
- **WHEN** ein Agent sich mit einer Agent-Card ohne Adresse anmeldet
- **THEN** antwortet die Registry mit Status 400 und nennt die fehlende Angabe
- **AND** das Verzeichnis bleibt unverändert

### Requirement: Anmeldung verlängern
Ein Lebenszeichen unter `POST /v1/agents/{id}/heartbeat` mit gültigem Token SHALL die Anmeldung um ihre Gültigkeitsdauer verlängern. Ohne Lebenszeichen MUST der Agent nach Ablauf aus dem Verzeichnis verschwinden.

#### Scenario: Regelmäßiges Lebenszeichen
- **GIVEN** ein Agent ist mit 15 Sekunden Gültigkeit angemeldet
- **WHEN** er alle 5 Sekunden ein Lebenszeichen schickt
- **THEN** steht er auch nach einer Minute im Verzeichnis

#### Scenario: Absturz
- **GIVEN** ein Agent ist mit 15 Sekunden Gültigkeit angemeldet
- **WHEN** er abstürzt und kein Lebenszeichen mehr schickt
- **THEN** steht er spätestens 15 Sekunden nach dem letzten Lebenszeichen nicht mehr im Verzeichnis

### Requirement: Agent abmelden
Die Registry SHALL einen Agenten unter `DELETE /v1/agents/{id}` mit gültigem Token sofort aus dem Verzeichnis nehmen.

#### Scenario: Agent wird beendet
- **WHEN** ein laufender Agent regulär beendet wird
- **THEN** meldet er sich ab und steht nicht mehr im Verzeichnis

### Requirement: Nur mit eigenem Token ändern
Die Registry MUST Lebenszeichen und Abmeldung mit fehlendem oder falschem Token mit Status 401 ablehnen, bei unbekannter oder abgelaufener ID mit Status 404. Token MUST NOT im Verzeichnis stehen.

#### Scenario: Falsches Token
- **WHEN** jemand einen Agenten mit einem falschen Token abmelden will
- **THEN** antwortet die Registry mit Status 401
- **AND** der Agent bleibt angemeldet

### Requirement: Verzeichnis im offenen Format
Die Registry SHALL alle gültig angemeldeten Agenten unter `GET /.well-known/ai-catalog.json` als AI Catalog in Version 0.9 liefern. Jeder Eintrag SHALL die vollständige Agent-Card enthalten, auch Felder, die die Registry nicht kennt.

#### Scenario: Zwei Agenten angemeldet
- **GIVEN** die Agenten für Zahnarzt- und Augenarzttermine sind angemeldet
- **WHEN** jemand das Verzeichnis abruft
- **THEN** enthält es zwei Einträge vom Typ `application/a2a-agent-card+json`, jeden mit eindeutiger Kennung und Agent-Card

#### Scenario: Niemand angemeldet
- **WHEN** jemand das Verzeichnis abruft und kein Agent angemeldet ist
- **THEN** ist die Antwort ein gültiger Katalog ohne Einträge

### Requirement: Selbstständig wieder anmelden
Ein Fachagent MUST auch ohne erreichbare Registry starten und Anfragen über A2A beantworten. Er SHALL die Anmeldung wiederholen, bis sie gelingt, und sich neu anmelden, wenn die Registry ihn nicht mehr kennt.

#### Scenario: Registry startet später
- **GIVEN** ein Fachagent läuft und die Registry noch nicht
- **WHEN** die Registry startet
- **THEN** steht der Agent spätestens 10 Sekunden danach im Verzeichnis

#### Scenario: Registry startet neu
- **GIVEN** beide Fachagenten sind angemeldet
- **WHEN** die Registry neu startet und dabei alle Anmeldungen verliert
- **THEN** stehen beide spätestens 10 Sekunden danach wieder im Verzeichnis, ohne selbst neu zu starten
