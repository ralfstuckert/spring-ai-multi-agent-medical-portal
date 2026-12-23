# Design

## Context

Motivation: siehe proposal.md, Why.

- `AppointmentSelection` erkennt Zustimmung und Ablehnung an ganzen Wörtern und Termine an Options-ID, Uhrzeit und Nummer. Datumsangaben entfernt es nur, damit ihre Ziffern nicht als Nummer gelten; verglichen werden sie nicht.
- Der Agent bucht, wenn die Nachricht zustimmt und keinen anderen Termin der Liste nennt.
- Ein Klick auf „Termin buchen“ wirkt wie die Eingabe „ja“ und ist nicht betroffen.
- Alle Termine einer Suche liegen am gleichen Tag.

## Goals / Non-Goals

**Goals:**
- Im Zweifel nachfragen. Eine überflüssige Rückfrage kostet ein weiteres „ja“, eine falsche Buchung einen Termin.

**Non-Goals:**
- Jede Formulierung verstehen. Unbekannte Zusätze zu einem „ja“ gelten weiter als Zustimmung.

## Decisions

**Zwei Prüfungen vor der Buchung.** Die Zustimmung gilt nur, wenn die Nachricht
1. kein Wort für einen Vorbehalt enthält: „aber“, „lieber“, „sondern“, „statt“, „stattdessen“, „früher“, „später“, „nächste Woche“, „nächsten Monat“, und
2. keinen Tag nennt, der dem vorgemerkten Termin widerspricht.

Die Prüfungen greifen erst, wenn die Nachricht keinen anderen Termin der Liste nennt. „Ja, aber lieber 15:20“ wechselt also weiterhin den Termin.

**Tage werden verglichen, nicht nur erkannt.** „Ja, den Termin morgen“ oder „ja, am 24.12.“ sind normale Zustimmungen. Verglichen werden Datum mit und ohne Jahr, Monatsnamen mit und ohne Tag, Wochentage sowie „heute“, „morgen“ und „übermorgen“. „Guten Morgen“ und „am Morgen“ sind keine Tagesangaben. Verworfen: jede Tagesangabe als Vorbehalt werten; das fragte gerade bei sorgfältigen Antworten unnötig nach. Ist der Beginn des Termins nicht lesbar, führt eine Tagesangabe zur Rückfrage.

**Wortliste statt Sprachmodell.** Der Agent arbeitet bisher ohne Modell und damit vorhersagbar. „Doch“ steht nicht auf der Liste, denn „ja doch“ ist eine Zustimmung.

**Eigene Rückfrage.** „Bitte bestätige mit ‚ja‘“ wäre nach einem „ja, aber …“ verwirrend. Die Antwort lautet sinngemäß: „Ich habe noch nichts gebucht. Vorgemerkt ist Praxis Mitte Berlin am 24.12.2026, 09:10 Uhr. Soll es dabei bleiben? Antworte mit ‚ja‘ oder ‚nein‘ oder nenne eine andere Zeit.“ Sie steht in einer Zeile, weil Ansicht und Modell nur die erste zeigen.

## Risks / Trade-offs

- [Harmlose Zusätze lösen eine Rückfrage aus, etwa „ja, aber bitte mit Kalendereintrag“] → Ein weiteres „ja“ bucht.
- [Das Modell des Hosts formuliert die Nachricht um] → Die Tool-Beschreibung verlangt sie wörtlich. Das ist unverändert.
- [Der Patient will wirklich einen anderen Tag] → Die Rückfrage verhindert nur die falsche Buchung. Eine neue Suche braucht weiterhin eine neue Unterhaltung.
