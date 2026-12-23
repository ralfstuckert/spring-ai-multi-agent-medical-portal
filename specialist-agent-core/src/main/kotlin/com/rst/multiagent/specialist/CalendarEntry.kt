package com.rst.multiagent.specialist

import com.rst.multiagent.shared.RecommendationOption
import java.time.format.DateTimeFormatter

/**
 * The booked appointment as iCalendar event (RFC 5545) that a phone offers to add to its
 * calendar after scanning it. Only the event without a calendar around it, which keeps the
 * QR code small.
 */
internal object CalendarEntry {

    /**
     * Local time without a zone, as the providers name it: it reads the same in every calendar.
     * Outlook shows a time in UTC as GMT instead of converting it.
     */
    private val LOCAL_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    /** Null if start or duration is unknown: an end would be a guess. */
    fun of(option: RecommendationOption, appointmentLabel: String, reference: String): String? {
        val start = option.startTime() ?: return null
        val minutes = option.durationMinutes?.takeIf { it > 0 } ?: return null
        // Long lines stay unfolded, as scanners do not reliably unfold them
        return listOfNotNull(
            "BEGIN:VEVENT",
            "SUMMARY:${plain("$appointmentLabel: ${option.title}")}",
            "DTSTART:${start.format(LOCAL_FORMAT)}",
            "DTEND:${start.plusMinutes(minutes.toLong()).format(LOCAL_FORMAT)}",
            option.address.takeIf { it.isNotBlank() }?.let { "LOCATION:${plain(it)}" },
            "DESCRIPTION:${plain("Referenz: $reference")}",
            "END:VEVENT",
        ).joinToString("") { "$it\r\n" }
    }

    /**
     * Without the characters the format wants escaped: phones show the backslash of an
     * escaped comma, and a bare one is not valid.
     */
    private fun plain(text: String): String = text.replace(Regex("[\\\\;,\\s]+"), " ").trim()
}
