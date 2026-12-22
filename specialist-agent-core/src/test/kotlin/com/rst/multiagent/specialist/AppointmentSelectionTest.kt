package com.rst.multiagent.specialist

import com.rst.multiagent.shared.RecommendationOption
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class AppointmentSelectionTest {

    /** X-1 at 08:00 to X-12 at 19:00, but X-3 at 10:20, so that nobody is free at 10:00. */
    private val options = (1..12).map { number ->
        val time = if (number == 3) "10:20" else "%02d:00".format(number + 7)
        RecommendationOption("X-$number", "Praxis", "", "2027-01-15 $time", "Kasse")
    }

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        textBlock = """
            X-12                | X-12
            x-1                 | X-1
            Nummer 2 bitte      | X-2
            2.                  | X-2
            10:20               | X-3
            10.20 Uhr           | X-3
            10 Uhr 20           | X-3
            um 11 Uhr           | X-4
            9:00                | X-2
            10 Uhr              | 10:00
            10.20               | none
            X-13                | none
            am 23.12.           | none
            am 12.01.2027       | none
            2027-01-12          | none
            13                  | none
            keine Ahnung        | none""",
    )
    fun `recognizes an option by ID, time and number`(message: String, expected: String) {
        val actual = when (val selection = AppointmentSelection.find(message, options)) {
            is Selection.Found -> selection.option.id
            is Selection.Unavailable -> selection.time.toString()
            is Selection.Ambiguous -> "ambiguous"
            Selection.None -> "none"
        }

        assertEquals(expected, actual)
    }
}
