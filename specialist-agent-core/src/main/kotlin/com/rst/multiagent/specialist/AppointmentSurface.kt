package com.rst.multiagent.specialist

import com.rst.multiagent.shared.A2ui
import com.rst.multiagent.shared.AgentReply
import com.rst.multiagent.shared.AppointmentActions
import com.rst.multiagent.shared.RecommendationOption
import com.rst.multiagent.shared.WorkflowPhase
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Describes a reply of the dialog as A2UI 1.0 surface in the basic catalog: the options
 * to choose from, the noted option to book, the booking, or just the reply text. Each
 * reply creates the surface of its task anew.
 */
object AppointmentSurface {

    fun messages(surfaceId: String, reply: AgentReply): List<Map<String, Any?>> {
        val components = Components()
        val body = when {
            reply.workflowState.phase == WorkflowPhase.BOOKED && reply.booking != null -> listOf(components.booking(reply))
            reply.workflowState.phase == WorkflowPhase.AWAITING_CONFIRMATION -> components.confirmation(reply)
            reply.workflowState.phase == WorkflowPhase.SEARCH_RESULTS_READY && reply.recommendations.isNotEmpty() ->
                reply.recommendations.mapIndexed { index, option -> components.option(index, option) }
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

    private val DISPLAY_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm 'Uhr'")

    private class Components {
        val all = mutableListOf<Map<String, Any?>>()

        fun add(id: String, component: String, vararg properties: Pair<String, Any?>): String {
            all += mapOf("id" to id, "component" to component) + properties
            return id
        }

        fun text(id: String, text: String, caption: Boolean = false): String =
            add(id, "Text", "text" to text, "variant" to if (caption) "caption" else "body")

        /** A button whose click sends [message] as the patient; [context] tells the agent the click over A2A. */
        fun button(id: String, label: String, action: String, message: String, context: Map<String, Any> = emptyMap(), primary: Boolean = false): String =
            add(
                id,
                "Button",
                "child" to text("${id}_label", label),
                "variant" to if (primary) "primary" else "default",
                "action" to mapOf("event" to mapOf("name" to action, "context" to context + (AppointmentActions.MESSAGE to message))),
            )

        fun option(index: Int, option: RecommendationOption): String {
            val id = "option_${index + 1}"
            val info = add(
                "${id}_info",
                "Column",
                "children" to listOf(text("${id}_title", option.title), text("${id}_details", details(option), caption = true)),
                "weight" to 1,
            )
            val row = add(
                "${id}_row",
                "Row",
                "children" to listOf(info, button(
                        "${id}_select",
                        "Wählen",
                        AppointmentActions.SELECT_OPTION,
                        AppointmentActions.selectOptionMessage(index + 1),
                        mapOf("number" to index + 1),
                    )),
                "align" to "center",
            )
            return add(id, "Card", "child" to row)
        }

        fun confirmation(reply: AgentReply): List<String> {
            val selected = reply.workflowState.context["selectedOptionId"]
                ?.let { id -> reply.recommendations.firstOrNull { it.id == id } }
            val decision = add(
                "decision",
                "Row",
                "children" to listOf(
                    button("book", "Buchen", AppointmentActions.CONFIRM_BOOKING, AppointmentActions.CONFIRM_BOOKING_MESSAGE, primary = true),
                    button("decline", "Andere Option", AppointmentActions.DECLINE_BOOKING, AppointmentActions.DECLINE_BOOKING_MESSAGE),
                ),
            )
            if (selected == null) return listOf(decision)
            val info = add(
                "selection_info",
                "Column",
                "children" to listOf(text("selection_title", selected.title), text("selection_details", details(selected), caption = true)),
            )
            return listOf(add("selection", "Card", "child" to info), decision)
        }

        fun booking(reply: AgentReply): String {
            val booking = checkNotNull(reply.booking)
            val info = add(
                "booking_info",
                "Column",
                "children" to listOf(
                    text("booking_title", "Termin gebucht"),
                    text("booking_summary", booking.summary),
                    text("booking_reference", "Referenz: ${booking.reference}", caption = true),
                ),
            )
            return add("booking", "Card", "child" to info)
        }

        private fun details(option: RecommendationOption) =
            listOf(formatStart(option.start), option.priceLabel, option.providerName).filter { it.isNotBlank() }.joinToString(" · ")

        /** The start as the patient reads it; the providers write ISO date and time with `T` or a space. */
        private fun formatStart(start: String): String =
            runCatching { LocalDateTime.parse(start.trim().replace(' ', 'T')).format(DISPLAY_FORMAT) }.getOrDefault(start)
    }
}
