package com.rst.multiagent.specialist

import com.rst.multiagent.shared.A2ui
import com.rst.multiagent.shared.AgentReply
import com.rst.multiagent.shared.AppointmentActions
import com.rst.multiagent.shared.RecommendationOption
import com.rst.multiagent.shared.WorkflowPhase
import java.time.format.DateTimeFormatter

/**
 * Describes a reply of the dialog as A2UI 1.0 surface in the basic catalog: the options
 * to choose from by practice, the noted option to book, the booking, or just the reply text. Each
 * reply creates the surface of its task anew.
 */
object AppointmentSurface {

    /** [appointmentLabel] names the kind of appointment in the calendar entry, like `Zahnarzttermin`. */
    fun messages(surfaceId: String, reply: AgentReply, appointmentLabel: String): List<Map<String, Any?>> {
        val components = Components()
        val body = when {
            reply.workflowState.phase == WorkflowPhase.BOOKED && reply.booking != null -> listOf(components.booking(reply, appointmentLabel))
            reply.workflowState.phase == WorkflowPhase.AWAITING_CONFIRMATION -> components.confirmation(reply)
            reply.workflowState.phase == WorkflowPhase.SEARCH_RESULTS_READY && reply.recommendations.isNotEmpty() ->
                reply.recommendations.byPractice().mapIndexed { index, practice -> components.practice(index, practice) }
            else -> emptyList()
        }
        // The booking card says it all; elsewhere the reply leads, without the option list it renders as text
        val heading = when {
            body.isEmpty() -> reply.assistantMessage
            reply.workflowState.phase == WorkflowPhase.BOOKED -> null
            else -> reply.assistantMessage.lineSequence().first()
        }
        components.add("root", "Column", "children" to listOfNotNull(heading?.let { components.text("message", it) }) + body)
        return listOf(
            mapOf(
                "version" to A2ui.VERSION,
                "createSurface" to mapOf(
                    "surfaceId" to surfaceId,
                    "catalogId" to A2ui.BASIC_CATALOG_ID,
                    "components" to components.all,
                ),
            ),
        )
    }

    private val DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")

    /** A row of the basic catalog does not wrap. */
    private const val SLOTS_PER_ROW = 4

    private class Components {
        val all = mutableListOf<Map<String, Any?>>()

        fun add(id: String, component: String, vararg properties: Pair<String, Any?>): String {
            all += mapOf("id" to id, "component" to component) + properties
            return id
        }

        fun text(id: String, text: String, caption: Boolean = false): String =
            add(id, "Text", "text" to text, "variant" to if (caption) "caption" else "body")

        fun button(
            id: String,
            label: String,
            action: String,
            context: Map<String, Any> = emptyMap(),
            primary: Boolean = false,
            accessibilityLabel: String? = null,
        ): String =
            add(
                id,
                "Button",
                "child" to text("${id}_label", label),
                "variant" to if (primary) "primary" else "default",
                "action" to mapOf("event" to mapOf("name" to action, "context" to context)),
                *listOfNotNull(accessibilityLabel?.let { "accessibility" to mapOf("label" to it) }).toTypedArray(),
            )

        fun practice(index: Int, options: List<RecommendationOption>): String {
            val id = "practice_${index + 1}"
            val first = options.first()
            val date = options.sharedDate()
            val info = add(
                "${id}_info",
                "Column",
                "children" to listOfNotNull(
                    text("${id}_title", first.title),
                    text("${id}_details", joined(date, first.priceLabel, first.providerName), caption = true),
                    first.description.takeIf { it.isNotBlank() }?.let { text("${id}_description", it, caption = true) },
                ) + slots(id, options, timeOnly = date != null),
            )
            return add(id, "Card", "child" to info)
        }

        /** One button for each option, in rows. */
        private fun slots(id: String, options: List<RecommendationOption>, timeOnly: Boolean): List<String> =
            options.mapIndexed { index, option ->
                button(
                    "${id}_slot_${index + 1}",
                    if (timeOnly) checkNotNull(option.startTime()).format(TIME_FORMAT) else option.displayStart(),
                    AppointmentActions.SELECT_OPTION,
                    mapOf("optionId" to option.id),
                    accessibilityLabel = "${option.title}, ${option.displayStart()}",
                )
            }.chunked(SLOTS_PER_ROW).mapIndexed { index, row -> add("${id}_slots_${index + 1}", "Row", "children" to row) }

        fun confirmation(reply: AgentReply): List<String> {
            val selected = reply.selectedOption()
            if (selected == null) return listOf(decision())
            val otherTimes = reply.recommendations.filter { it.practiceKey() == selected.practiceKey() && it.id != selected.id }
            val timeOnly = (otherTimes + selected).sharedDate() != null
            val info = add(
                "selection_info",
                "Column",
                "children" to listOf(
                    text("selection_title", selected.title),
                    text("selection_start", selected.displayStart()),
                    text("selection_details", joined(selected.priceLabel, selected.providerName), caption = true),
                ) + if (otherTimes.isEmpty()) {
                    emptyList()
                } else {
                    listOf(text("other_times", "Andere Zeiten", caption = true)) + slots("other", otherTimes, timeOnly)
                },
            )
            return listOf(add("selection", "Card", "child" to info), decision())
        }

        /** The buttons that end or leave the confirmation. */
        private fun decision(): String = add(
            "decision",
            "Row",
            "children" to listOf(
                button("book", "Termin buchen", AppointmentActions.CONFIRM_BOOKING, primary = true),
                button("decline", "Andere Praxis", AppointmentActions.DECLINE_BOOKING),
            ),
        )

        fun booking(reply: AgentReply, appointmentLabel: String): String {
            val booking = checkNotNull(reply.booking)
            val booked = reply.selectedOption()
            val appointment = booked?.let {
                listOfNotNull(
                    text("booking_practice", it.title),
                    text("booking_start", it.displayStart()),
                    it.address.takeIf(String::isNotBlank)?.let { address -> text("booking_address", address) },
                )
            }.orEmpty()
            val calendar = booked
                ?.let { CalendarEntry.of(it, appointmentLabel, booking.reference) }
                ?.let { entry -> calendar(booked, entry) }
                .orEmpty()
            val info = add(
                "booking_info",
                "Column",
                "children" to listOf(text("booking_title", "Termin gebucht")) + appointment + listOf(
                    text("booking_summary", booking.summary, caption = true),
                    text("booking_reference", "Referenz: ${booking.reference}", caption = true),
                ) + calendar,
            )
            return add("booking", "Card", "child" to info)
        }

        /** The calendar entry as QR code; its label names the appointment for those who cannot see it. */
        private fun calendar(option: RecommendationOption, entry: String): List<String> = listOf(
            text("booking_calendar", "Für den Kalender mit der Handykamera scannen:", caption = true),
            add(
                "booking_qr",
                "Image",
                "url" to QrCode.dataUrl(entry),
                "accessibility" to mapOf(
                    "label" to "QR-Code mit dem Termin: " +
                        listOf(option.title, option.displayStart(), option.address).filter { it.isNotBlank() }.joinToString(", "),
                ),
            ),
        )

        /** The option that is held or booked. */
        private fun AgentReply.selectedOption(): RecommendationOption? =
            workflowState.context["selectedOptionId"]?.let { id -> recommendations.firstOrNull { it.id == id } }

        private fun joined(vararg details: String?) = details.filterNot { it.isNullOrBlank() }.joinToString(" · ")

        /** The date of the options, if all are on the same one: then the time tells them apart. */
        private fun List<RecommendationOption>.sharedDate(): String? =
            map { it.startTime()?.toLocalDate() }.distinct().singleOrNull()?.format(DATE_FORMAT)
    }
}
