package com.rst.multiagent.specialist

import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.decoder.Decoder
import com.rst.multiagent.shared.AgentReply
import com.rst.multiagent.shared.BookingConfirmation
import com.rst.multiagent.shared.RecommendationOption
import com.rst.multiagent.shared.WorkflowPhase
import com.rst.multiagent.shared.WorkflowState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.util.Base64

class CalendarEntryTest {

    @ParameterizedTest
    @CsvSource(
        // Winter and summer time, and an end on the next day
        "2026-12-24 10:20, 30, 20261224T102000, 20261224T105000",
        "2027-07-01 10:20, 45, 20270701T102000, 20270701T110500",
        "2026-12-24T23:50, 30, 20261224T235000, 20261225T002000",
    )
    fun `names start and end in local time without a zone`(start: String, minutes: Int, expectedStart: String, expectedEnd: String) {
        val lines = checkNotNull(entry(option(start = start, durationMinutes = minutes))).split("\r\n")

        assertTrue("DTSTART:$expectedStart" in lines)
        assertTrue("DTEND:$expectedEnd" in lines)
    }

    @Test
    fun `leaves out the characters the format wants escaped`() {
        assertEquals(
            listOf(
                "BEGIN:VEVENT",
                "SUMMARY:Zahnarzttermin: Praxis A B C",
                "DTSTART:20261224T102000",
                "DTEND:20261224T105000",
                "LOCATION:Musterstraße 1 Berlin Hof",
                "DESCRIPTION:Referenz: REF-1",
                "END:VEVENT",
                "",
            ),
            entry(option(title = "Praxis A; B\\C", address = "Musterstraße 1, Berlin\nHof"))?.split("\r\n"),
        )
    }

    @Test
    fun `makes no entry without a known start and duration`() {
        assertNull(entry(option(durationMinutes = null)))
        assertNull(entry(option(durationMinutes = 0)))
        assertNull(entry(option(start = "morgen früh")))
    }

    @Test
    fun `shows the booking with place, time and a readable QR code`() {
        // The longest names of the mocks
        val option = option(title = "Praxis Spreebogen Frankfurt am Main", address = "Beispielstraße 61, Frankfurt am Main")
        val components = booked(option)

        assertEquals("### Termin gebucht", components["message"]?.get("text"))
        assertEquals("#### Praxis Spreebogen Frankfurt am Main", components["booking_practice"]?.get("text"))
        assertEquals("24.12.2026, 10:20 Uhr", components["booking_start"]?.get("text"))
        assertEquals("Beispielstraße 61, Frankfurt am Main", components["booking_address"]?.get("text"))
        assertEquals("Referenz: REF-1", components["booking_reference"]?.get("text"))
        assertTrue(components.values.none { it["component"] == "Button" })

        val image = components.getValue("booking_qr")
        assertEquals(entry(option), decoded(image["url"] as String))
        assertEquals(
            mapOf("label" to "QR-Code mit dem Termin: Praxis Spreebogen Frankfurt am Main, 24.12.2026, 10:20 Uhr, Beispielstraße 61, Frankfurt am Main"),
            image["accessibility"],
        )
        assertTrue("booking_qr" in components.getValue("booking_info")["children"] as List<*>)
    }

    @Test
    fun `shows the booking without QR code if the duration is unknown`() {
        val components = booked(option(durationMinutes = null, address = ""))

        assertEquals("Referenz: REF-1", components["booking_reference"]?.get("text"))
        assertTrue(listOf("booking_qr", "booking_calendar", "booking_address", "booking_address_icon").none { it in components })
    }

    @Test
    fun `leads without an icon and names no color if the agent has none`() {
        val components = booked(option())
        val surface = AppointmentSurface.messages("s", AgentReply("Hallo", WorkflowState()), "Zahnarzt").single()["createSurface"] as Map<*, *>
        assertTrue("metadata" !in surface)

        assertEquals("message", (components.getValue("root")["children"] as List<*>).first())
        assertTrue("specialty" !in components)
    }

    private fun entry(option: RecommendationOption) = CalendarEntry.of(option, "Zahnarzttermin", "REF-1")

    private fun option(
        title: String = "Praxis Mitte Berlin",
        start: String = "2026-12-24 10:20",
        address: String = "Musterstraße 12, Berlin",
        durationMinutes: Int? = 30,
    ) = RecommendationOption("X-1", title, "Kontrolle", start, "Kasse", "p", "Verbund", address = address, durationMinutes = durationMinutes)

    /** The components of the surface after the booking, by their ID. */
    private fun booked(option: RecommendationOption): Map<String, Map<*, *>> {
        val reply = AgentReply(
            assistantMessage = "Gebucht",
            workflowState = WorkflowState(phase = WorkflowPhase.BOOKED, context = mapOf("selectedOptionId" to option.id)),
            recommendations = listOf(option.copy(id = "X-0", title = "Andere"), option),
            booking = BookingConfirmation("REF-1", "Zahnarzttermin X-1 wurde reserviert."),
        )
        val surface = AppointmentSurface.messages("s", reply, "Zahnarzt").single()["createSurface"] as Map<*, *>
        return (surface["components"] as List<*>).map { it as Map<*, *> }.associateBy { it["id"] as String }
    }

    /** Reads the modules back from the drawn path, without the border. */
    private fun decoded(dataUrl: String): String {
        val svg = String(Base64.getDecoder().decode(dataUrl.removePrefix("data:image/svg+xml;base64,")))
        val size = Regex("viewBox=\"0 0 (\\d+) ").find(svg)!!.groupValues[1].toInt() - 8
        val matrix = BitMatrix(size)
        Regex("M(\\d+) (\\d+)h(\\d+)v1h-").findAll(svg).forEach { match ->
            val (x, y, width) = match.destructured.toList().map(String::toInt)
            matrix.setRegion(x - 4, y - 4, width, 1)
        }
        return Decoder().decode(matrix).text
    }
}
