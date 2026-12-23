package com.rst.multiagent.specialist

import com.rst.multiagent.shared.RecommendationOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.time.LocalDate

/** The held option is on Thursday, 24.12.2026; today is the day before. */
class AppointmentAgreementTest {

    @ParameterizedTest
    @ValueSource(
        strings = [
            "ja", "ja doch", "Ja, bitte buchen", "mach das",
            "ja, am 24.12.2026", "ja, am 24.12.26", "ja, am 24.12.", "ja, am 24. 12.", "ja, 2026-12-24",
            "ja, am 24. Dezember", "ja, am 24 Dez. 2026", "ja, im Dezember",
            "ja, am Donnerstag", "ja, den Termin morgen", "ja, MORGEN früh", "Guten Morgen, ja", "ja, am Morgen passt es",
            // Only whole words count
            "ja, Frau Mainzer kommt mit", "ja, der Abermann-Termin", "ja, Sommertag",
        ],
    )
    fun `agrees to the held option`(message: String) = assertTrue(agrees(message))

    @ParameterizedTest
    @ValueSource(
        strings = [
            "ja, aber lieber im Januar", "ja, aber", "ja, lieber anders", "ja, sondern", "ja, statt dem", "ja, stattdessen",
            "ja, etwas früher", "ja, SPÄTER", "ja, nächste Woche", "ja, nächsten Monat",
            "ja, am 27.12.2026", "ja, am 24.12.2027", "ja, am 24.12.27", "ja, am 27.12.", "ja, am 24.1.", "ja, 2026-12-27",
            "ja, am 27. Dezember", "ja, am 24. Januar", "ja, am 24. Dezember 2027", "ja, im Januar", "ja, im März", "ja, im Mai",
            "ja, am Freitag", "ja, am Sonnabend", "ja, heute", "ja, übermorgen", "ja, am 24.12. oder 27.12.",
        ],
    )
    fun `asks if the agreement has a reservation or names another day`(message: String) {
        assertFalse(agrees(message))
        assertTrue(AppointmentSelection.isConfirmation(message))
    }

    @Test
    fun `does not guess the day of an unreadable start`() {
        assertEquals(listOf(true, false), listOf("ja", "ja, morgen").map { agrees(it, start = "nach Absprache") })
    }

    private fun agrees(message: String, start: String = "2026-12-24 09:10") = AppointmentSelection.agreesTo(
        RecommendationOption("X-1", "Praxis Eins", "Kontrolle", start, "Kasse"),
        message,
        LocalDate.of(2026, 12, 23),
    )
}
