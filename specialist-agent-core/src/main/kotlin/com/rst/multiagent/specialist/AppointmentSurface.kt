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

    /**
     * [doctorLabel] names the specialty, like `Zahnarzt`, and [iconPath] draws it next to the
     * heading. Without a [heading] the reply leads the surface. [accentHue] colors it.
     */
    fun messages(
        surfaceId: String,
        reply: AgentReply,
        doctorLabel: String,
        iconPath: String? = null,
        heading: String? = null,
        accentHue: Int? = null,
    ): List<Map<String, Any?>> {
        val components = Components()
        val body = when {
            reply.workflowState.phase == WorkflowPhase.BOOKED && reply.booking != null -> listOf(components.booking(reply, "${doctorLabel}termin"))
            reply.workflowState.phase == WorkflowPhase.AWAITING_CONFIRMATION -> components.confirmation(reply)
            reply.workflowState.phase == WorkflowPhase.SEARCH_RESULTS_READY && reply.recommendations.isNotEmpty() ->
                reply.recommendations.byPractice().mapIndexed { index, practice -> components.practice(index, practice) }
            else -> emptyList()
        }
        // The reply leads without the option list it renders as text; alone it stays plain text
        val message = when {
            body.isEmpty() -> components.text("message", reply.assistantMessage)
            reply.workflowState.phase == WorkflowPhase.BOOKED -> components.heading("message", "Termin gebucht")
            else -> components.heading("message", heading ?: reply.assistantMessage.lineSequence().first())
        }
        val header = iconPath?.takeIf { it.isNotBlank() }
            ?.let { components.row("header", components.icon("specialty", it, doctorLabel), message) }
            ?: message
        components.add("root", "Column", "children" to listOf(header) + body)
        return listOf(
            mapOf(
                "version" to A2ui.VERSION,
                "createSurface" to buildMap {
                    put("surfaceId", surfaceId)
                    put("catalogId", A2ui.BASIC_CATALOG_ID)
                    put("components", components.all)
                    accentHue?.let { put("metadata", mapOf("extensions" to mapOf(A2ui.ACCENT_HUE to it))) }
                },
            ),
        )
    }

    private val DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm")

    /** A row of the basic catalog does not wrap. */
    private const val SLOTS_PER_ROW = 4

    /**
     * Drawn as path, as the named icons of the catalog need a font that the view does not have.
     * From Material Design Icons (pictogrammers.com), Apache License 2.0.
     */
    private object Icons {
        const val CLOCK = "M12,20A8,8 0 0,0 20,12A8,8 0 0,0 12,4A8,8 0 0,0 4,12A8,8 0 0,0 12,20M12,2A10,10 0 0,1 22,12A10,10 0 0,1 12,22C6.47,22 2,17.5 2,12A10,10 0 0,1 12,2M12.5,7V12.25L17,14.92L16.25,16.15L11,13V7H12.5Z"
        const val PLACE = "M12,11.5A2.5,2.5 0 0,1 9.5,9A2.5,2.5 0 0,1 12,6.5A2.5,2.5 0 0,1 14.5,9A2.5,2.5 0 0,1 12,11.5M12,2A7,7 0 0,0 5,9C5,14.25 12,22 12,22C12,22 19,14.25 19,9A7,7 0 0,0 12,2Z"
        const val CHECK = "M12 2C6.5 2 2 6.5 2 12S6.5 22 12 22 22 17.5 22 12 17.5 2 12 2M10 17L5 12L6.41 10.59L10 14.17L17.59 6.58L19 8L10 17Z"
    }

    private class Components {
        val all = mutableListOf<Map<String, Any?>>()

        fun add(id: String, component: String, vararg properties: Pair<String, Any?>): String {
            all += mapOf("id" to id, "component" to component) + properties
            return id
        }

        fun text(id: String, text: String, caption: Boolean = false): String =
            add(id, "Text", "text" to text, "variant" to if (caption) "caption" else "body")

        /** The catalog has no variant for headings, it leaves them to Markdown. */
        fun heading(id: String, text: String, level: Int = 3): String = text(id, "${"#".repeat(level)} $text")

        /** Without a [label] the icon is decoration and screen readers skip it. */
        fun icon(id: String, path: String, label: String? = null): String = add(
            id,
            "Icon",
            "name" to mapOf("svgPath" to path),
            *listOfNotNull(label?.let { "accessibility" to mapOf("label" to it) }).toTypedArray(),
        )

        fun row(id: String, vararg children: String): String =
            add(id, "Row", "children" to children.toList(), "align" to "center")

        private fun textWithIcon(id: String, path: String, text: String): String =
            row("${id}_row", icon("${id}_icon", path), text(id, text))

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
                    heading("${id}_title", first.title, level = 4),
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
                    heading("selection_title", selected.title, level = 4),
                    textWithIcon("selection_start", Icons.CLOCK, selected.displayStart()),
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
                    row("booking_practice_row", icon("booking_done", Icons.CHECK), heading("booking_practice", it.title, level = 4)),
                    textWithIcon("booking_start", Icons.CLOCK, it.displayStart()),
                    it.address.takeIf(String::isNotBlank)?.let { address -> textWithIcon("booking_address", Icons.PLACE, address) },
                )
            }.orEmpty()
            val calendar = booked
                ?.let { CalendarEntry.of(it, appointmentLabel, booking.reference) }
                ?.let { entry -> calendar(booked, entry) }
                .orEmpty()
            val info = add(
                "booking_info",
                "Column",
                "children" to appointment + listOf(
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
