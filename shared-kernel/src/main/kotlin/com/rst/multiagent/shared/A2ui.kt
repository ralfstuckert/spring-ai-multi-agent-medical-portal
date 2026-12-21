package com.rst.multiagent.shared

import org.a2aproject.sdk.spec.DataPart
import org.a2aproject.sdk.spec.Message
import org.a2aproject.sdk.spec.Part
import java.time.Instant

/**
 * A2UI 1.0 over A2A, as the portal uses it: a client that can render the basic catalog
 * announces it in the metadata of its message, an agent then adds its surfaces as data
 * parts to the reply, and a click comes back as data part with an action.
 */
object A2ui {

    const val VERSION = "1.0"
    const val EXTENSION_URI = "https://a2ui.org/a2a-extension/a2ui/v1.0"
    const val MIME_TYPE = "application/a2ui+json"
    const val BASIC_CATALOG_ID = "https://a2ui.org/specification/v1_0/catalogs/basic/catalog.json"

    /** Metadata key of the message under which a client announces what it renders. */
    const val RENDERER_CAPABILITIES = "a2uiRendererCapabilities"

    private val PART_METADATA: Map<String, Any> = mapOf("mimeType" to MIME_TYPE)

    /** What an agent can render, for the A2UI extension in its card. */
    val agentCapabilities: Map<String, Any> = mapOf(VERSION to mapOf("supportedCatalogIds" to listOf(BASIC_CATALOG_ID)))

    /** Message metadata of a client that renders the basic catalog. */
    val rendererCapabilities: Map<String, Any> = mapOf(
        RENDERER_CAPABILITIES to mapOf(VERSION to mapOf("supportedCatalogIds" to listOf(BASIC_CATALOG_ID))),
    )

    /** Whether the message announces a renderer of the basic catalog. */
    fun announced(message: Message?): Boolean {
        val capabilities = message?.metadata()?.get(RENDERER_CAPABILITIES) as? Map<*, *> ?: return false
        val version = capabilities[VERSION] as? Map<*, *> ?: return false
        return (version["supportedCatalogIds"] as? List<*>)?.contains(BASIC_CATALOG_ID) == true
    }

    /** One data part for each A2UI message an agent sends. */
    fun messageParts(messages: List<Map<String, Any?>>): List<Part<*>> = messages.map { DataPart(it, PART_METADATA) }

    /** The A2UI messages in the parts of a reply, in order. */
    fun messages(parts: List<Part<*>>): List<Map<String, Any?>> =
        parts.filterIsInstance<DataPart>()
            .filter { it.metadata()?.get("mimeType") == MIME_TYPE }
            .mapNotNull { part -> (part.data() as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value } }
            .filter { "action" !in it }

    /** A click as A2UI event, sent back to the agent as data part. */
    fun actionPart(surfaceId: String, name: String, context: Map<String, Any?>): Part<*> = DataPart(
        mapOf(
            "version" to VERSION,
            "action" to mapOf(
                "name" to name,
                "surfaceId" to surfaceId,
                "sourceComponentId" to "",
                "timestamp" to Instant.now().toString(),
                "context" to context,
            ),
        ),
        PART_METADATA,
    )

    /** The click in a part, if it is one: its name and context. */
    fun action(part: Part<*>): Action? {
        if (part !is DataPart || part.metadata()?.get("mimeType") != MIME_TYPE) return null
        val action = (part.data() as? Map<*, *>)?.get("action") as? Map<*, *> ?: return null
        val name = action["name"] as? String ?: return null
        val context = (action["context"] as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value } ?: emptyMap()
        return Action(name, context)
    }

    data class Action(val name: String, val context: Map<String, Any?>)
}

/**
 * The clicks on the appointment surfaces of the portal and the input each stands for:
 * a click works exactly like typing that input.
 */
object AppointmentActions {
    const val SELECT_OPTION = "select_option"
    const val CONFIRM_BOOKING = "confirm_booking"
    const val DECLINE_BOOKING = "decline_booking"

    /**
     * Field in the context of each action with the message a click sends as the patient
     * through the host: the model of the host then continues the dialog with it.
     */
    const val MESSAGE = "message"

    fun selectOptionMessage(number: Int) = "Ich wähle Option $number."
    const val CONFIRM_BOOKING_MESSAGE = "Ja, bitte buchen."
    const val DECLINE_BOOKING_MESSAGE = "Bitte nicht buchen, ich möchte eine andere Option."

    fun text(action: A2ui.Action): String = when (action.name) {
        SELECT_OPTION -> when (val number = action.context["number"]) {
            is Number -> number.toInt().toString()
            else -> number.toString()
        }
        CONFIRM_BOOKING -> "ja"
        DECLINE_BOOKING -> "nein"
        else -> action.name
    }
}
