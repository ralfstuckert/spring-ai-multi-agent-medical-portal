# Design

## Context

Motivation: siehe proposal.md, Why. Die Ports stehen in den `application.yml` der Dienste, als Vorgabe in `OrchestratorProperties`, in den Skripten und in den Anleitungen.

## Goals / Non-Goals

**Goals:**
- Beide Anwendungen laufen ohne besondere Einstellung nebeneinander.

**Non-Goals:**
- Ports über eine gemeinsame Einstellung wählbar machen.

## Decisions

**Fester neuer Bereich statt Variable.** Jeder Port steigt um 1000, die Zuordnung bleibt damit erkennbar. Eine Variable müsste in allen Diensten, Skripten und Anleitungen ankommen, ohne dass die Demo etwas davon hat.

**Das Medical Portal zieht um.** Am Cruise Portal arbeitet gerade ein anderer, noch offener Change.

## Risks / Trade-offs

- [Ein Host mit der alten Adresse erreicht das falsche Portal oder keines] → Die Anleitung nennt die neue Adresse.
