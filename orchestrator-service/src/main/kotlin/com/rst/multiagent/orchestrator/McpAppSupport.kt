package com.rst.multiagent.orchestrator

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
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
    const val A2UI_MIME_TYPE = "application/a2ui+json"

    private val objectMapper = jacksonObjectMapper()

    /** `_meta` of a tool whose result the app shows; ChatGPT still reads its older alias. */
    fun toolMeta(): Map<String, Any> = mapOf(
        "ui" to mapOf("resourceUri" to RESOURCE_URI),
        "ui/resourceUri" to RESOURCE_URI,
        "openai/outputTemplate" to RESOURCE_URI,
    )

    /** Whether the client announced MCP Apps when it initialized the session. */
    fun supportsApps(exchange: McpSyncServerExchange?): Boolean {
        val extension = exchange?.clientCapabilities?.extensions()?.get(EXTENSION_ID) ?: return false
        val mimeTypes = extension["mimeTypes"] as? List<*> ?: return false
        return RESOURCE_MIME_TYPE in mimeTypes
    }

    /**
     * A2UI messages as embedded resource of a tool result, as the app expects them. The
     * audience tells hosts to keep the raw JSON out of the model context, as the A2UI guide
     * for MCP recommends.
     */
    fun a2uiContent(messages: List<Map<String, Any?>>): McpSchema.EmbeddedResource =
        McpSchema.EmbeddedResource(
            McpSchema.Annotations(listOf(McpSchema.Role.USER), null),
            McpSchema.TextResourceContents("a2ui://medical-portal/surface", A2UI_MIME_TYPE, objectMapper.writeValueAsString(messages), null),
        )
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
