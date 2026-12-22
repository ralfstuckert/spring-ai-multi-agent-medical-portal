package com.rst.multiagent.orchestrator

import com.rst.multiagent.shared.ConversationSnapshot
import com.rst.multiagent.shared.ConversationStepResult
import com.rst.multiagent.shared.MessageRole
import io.modelcontextprotocol.server.McpServerFeatures
import io.modelcontextprotocol.server.McpSyncServerExchange
import io.modelcontextprotocol.spec.McpSchema
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.io.ClassPathResource

/**
 * The MCP App of the portal (MCP Apps extension): an HTML page that the host shows in a
 * sandboxed iframe next to the result of `conversation_step`. The page renders the A2UI
 * surfaces of the specialist agents.
 */
object McpAppSupport {

    const val RESOURCE_URI = "ui://medical-portal/appointment"
    const val RESOURCE_MIME_TYPE = "text/html;profile=mcp-app"
    const val EXTENSION_ID = "io.modelcontextprotocol/ui"

    /** `_meta` of a tool whose result the app shows; ChatGPT still reads its older alias. */
    fun toolMeta(visibility: List<String>? = null): Map<String, Any> = mapOf(
        "ui" to buildMap {
            put("resourceUri", RESOURCE_URI)
            visibility?.let { put("visibility", it) }
        },
        "ui/resourceUri" to RESOURCE_URI,
        "openai/outputTemplate" to RESOURCE_URI,
    )

    /** Whether the client announced MCP Apps when it initialized the session. */
    fun supportsApps(exchange: McpSyncServerExchange?): Boolean {
        val extension = exchange?.clientCapabilities?.extensions()?.get(EXTENSION_ID) ?: return false
        val mimeTypes = extension["mimeTypes"] as? List<*> ?: return false
        return RESOURCE_MIME_TYPE in mimeTypes
    }

    /** Key of the A2UI messages in `_meta` of a tool result, as the A2UI extension for MCP names it. */
    const val A2UI_META_KEY = "org.a2ui/ui"

    /** Added to the shortened reply when the view shows the details. */
    const val VIEW_NOTE = "Die Terminansicht zeigt dem Patienten die Einzelheiten und nimmt seine Auswahl per Klick entgegen."

    /**
     * The reply for the model of a host that shows the view: only its first line, which the
     * view also shows as heading, and a note on the view. A model that reads the options
     * writes them down again, whatever a hint says; the stored history keeps the full reply.
     */
    fun shortenedForView(result: ConversationStepResult): ConversationStepResult =
        result.copy(assistantMessage = shortened(result.assistantMessage))

    /**
     * The conversation for the model of such a host, which reads the options from the history
     * as well. Replies of one line, like the held option and the booking, stay as they are.
     */
    fun shortenedForView(snapshot: ConversationSnapshot): ConversationSnapshot = snapshot.copy(
        messages = snapshot.messages.map { message ->
            if (message.role == MessageRole.ASSISTANT && '\n' in message.text.trim()) {
                message.copy(text = shortened(message.text))
            } else {
                message
            }
        },
    )

    private fun shortened(reply: String): String {
        val heading = reply.trim().lineSequence().first().trim().removeSuffix(":")
        val sentence = if (heading.endsWith('.') || heading.endsWith('?') || heading.endsWith('!')) heading else "$heading."
        return "$sentence $VIEW_NOTE"
    }

    /**
     * A2UI messages in `_meta` of a tool result: hosts pass `_meta` to the app but not to the
     * model. Claude Desktop gives an embedded resource to the model and only a placeholder to
     * the app, whatever its audience says.
     */
    fun a2uiMeta(messages: List<Map<String, Any?>>): Map<String, Any> = mapOf(A2UI_META_KEY to mapOf("messages" to messages))
}

@Configuration(proxyBeanMethods = false)
class McpAppConfiguration {

    /** The page, built into one HTML file by the module a2ui-mcp-app. */
    @Bean
    fun mcpAppResources(): List<McpServerFeatures.SyncResourceSpecification> {
        val html = ClassPathResource("mcp-app/index.html").inputStream.use { it.readBytes().decodeToString() }
        val resource = McpSchema.Resource.builder()
            .uri(McpAppSupport.RESOURCE_URI)
            .name("appointment")
            .title("Terminbuchung")
            .description("Shows appointment options, the confirmation and the booking of the medical services portal.")
            .mimeType(McpAppSupport.RESOURCE_MIME_TYPE)
            .build()
        return listOf(
            McpServerFeatures.SyncResourceSpecification(resource) { _, _ ->
                McpSchema.ReadResourceResult(
                    listOf(McpSchema.TextResourceContents(McpAppSupport.RESOURCE_URI, McpAppSupport.RESOURCE_MIME_TYPE, html, null)),
                )
            },
        )
    }
}
