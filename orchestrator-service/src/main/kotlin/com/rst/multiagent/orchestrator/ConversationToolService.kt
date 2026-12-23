package com.rst.multiagent.orchestrator

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.rst.multiagent.shared.A2ui
import com.rst.multiagent.shared.ConversationChannel
import com.rst.multiagent.shared.ConversationSnapshot
import com.rst.multiagent.shared.McpSchemaSupport
import io.modelcontextprotocol.server.McpServerFeatures
import io.modelcontextprotocol.server.McpSyncServerExchange
import io.modelcontextprotocol.spec.McpSchema
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.stereotype.Component

@Component
class ConversationToolService(
    private val orchestratorService: ConversationOrchestratorService,
) {

    fun conversation_step(conversationId: String?, userMessage: String, ui: Boolean = false): StepOutcome =
        orchestratorService.respond(conversationId, userMessage, ConversationChannel.MCP, ui)

    fun conversation_action(conversationId: String, action: A2ui.Action, surfaceId: String?): StepOutcome =
        orchestratorService.click(conversationId, action, surfaceId)

    fun conversation_view(conversationId: String): StepOutcome =
        orchestratorService.view(conversationId)

    fun get_conversation_state(conversationId: String): ConversationSnapshot =
        orchestratorService.getConversation(conversationId)

    fun cancel_conversation(conversationId: String): ConversationSnapshot =
        orchestratorService.cancelConversation(conversationId)
}

@Configuration
class McpToolConfiguration {
    // Timestamps of the history as ISO text, as the REST API writes them
    private val objectMapper = jacksonObjectMapper()
        .registerModule(JavaTimeModule())
        .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
    private val portalName = "medical services portal"

    @Bean
    fun conversationMcpTools(
        toolService: ConversationToolService,
    ): List<McpServerFeatures.SyncToolSpecification> = listOf(
        syncTool(
            tool = tool(
                name = "conversation_step",
                title = "Conversation Step",
                description = "Start or continue a conversation with the $portalName. Use this when the user sends a new message.",
                properties = mapOf(
                    "conversationId" to nullableStringProperty(
                        "Optional existing conversation id in the $portalName. Leave null to start a new conversation.",
                    ),
                    "userMessage" to stringProperty(
                        "The latest message of the patient, word for word. Never write a message on the patient's behalf, " +
                            "for example to see options or details; the portal takes every message as the patient's input.",
                    ),
                ),
                required = listOf("userMessage"),
                annotations = McpSchema.ToolAnnotations(
                    "Conversation Step",
                    false,
                    false,
                    false,
                    false,
                    false,
                ),
                meta = McpAppSupport.toolMeta(),
            ),
            objectMapper = objectMapper,
        ) { exchange, args ->
            toolService.conversation_step(
                conversationId = optionalStringArg(args, "conversationId"),
                userMessage = requiredStringArg(args, "userMessage"),
                // Only a client that shows MCP Apps can show the surface of the agent
                ui = McpAppSupport.supportsApps(exchange),
            )
        },
        syncTool(
            tool = tool(
                name = "conversation_action",
                title = "Conversation Action",
                description = "Send a click of the patient on the appointment view of the $portalName to the assigned agent. Only the appointment view calls this tool.",
                properties = mapOf(
                    "conversationId" to stringProperty("Conversation id in the $portalName."),
                    "action" to stringProperty("Name of the clicked action."),
                    "context" to mapOf("type" to "object", "description" to "Context of the clicked action."),
                    "surfaceId" to nullableStringProperty("Id of the A2UI surface that was clicked."),
                ),
                required = listOf("conversationId", "action"),
                annotations = McpSchema.ToolAnnotations("Conversation Action", false, false, false, false, false),
                meta = McpAppSupport.toolMeta(visibility = listOf("app")),
            ),
            objectMapper = objectMapper,
        ) { _, args ->
            toolService.conversation_action(
                conversationId = requiredStringArg(args, "conversationId"),
                action = A2ui.Action(
                    name = requiredStringArg(args, "action"),
                    context = (args["context"] as? Map<*, *>)?.entries?.associate { it.key.toString() to it.value } ?: emptyMap(),
                ),
                surfaceId = optionalStringArg(args, "surfaceId"),
            )
        },
        syncTool(
            tool = tool(
                name = "conversation_view",
                title = "Conversation View",
                description = "Read the current state of a conversation in the $portalName with its appointment view. Only the appointment view calls this tool, when the host loads it.",
                properties = mapOf(
                    "conversationId" to stringProperty("Conversation id in the $portalName."),
                ),
                required = listOf("conversationId"),
                annotations = McpSchema.ToolAnnotations("Conversation View", true, false, true, false, false),
                meta = McpAppSupport.toolMeta(visibility = listOf("app")),
            ),
            objectMapper = objectMapper,
        ) { _, args ->
            toolService.conversation_view(conversationId = requiredStringArg(args, "conversationId"))
        },
        syncTool(
            tool = tool(
                name = "get_conversation_state",
                title = "Get Conversation State",
                description = "Fetch the current state of an existing conversation in the $portalName. Use this when you only need to read status and history.",
                properties = mapOf(
                    "conversationId" to stringProperty("Conversation id in the $portalName to inspect."),
                ),
                required = listOf("conversationId"),
                outputSchema = McpSchemaSupport.conversationSnapshotSchema(),
                annotations = McpSchema.ToolAnnotations(
                    "Get Conversation State",
                    true,
                    false,
                    true,
                    false,
                    false,
                ),
            ),
            objectMapper = objectMapper,
        ) { _, args ->
            toolService.get_conversation_state(
                conversationId = requiredStringArg(args, "conversationId"),
            )
        },
        syncTool(
            tool = tool(
                name = "cancel_conversation",
                title = "Cancel Conversation",
                description = "Cancel an active conversation in the $portalName and stop further orchestration for it. Use this when the user explicitly wants to stop the workflow.",
                properties = mapOf(
                    "conversationId" to stringProperty("Conversation id in the $portalName to cancel."),
                ),
                required = listOf("conversationId"),
                annotations = McpSchema.ToolAnnotations(
                    "Cancel Conversation",
                    false,
                    false,
                    false,
                    false,
                    false,
                ),
            ),
            objectMapper = objectMapper,
        ) { _, args ->
            toolService.cancel_conversation(
                conversationId = requiredStringArg(args, "conversationId"),
            )
        },
    )

    private fun syncTool(
        tool: McpSchema.Tool,
        objectMapper: ObjectMapper,
        handler: (McpSyncServerExchange, Map<String, Any?>) -> Any,
    ): McpServerFeatures.SyncToolSpecification =
        McpServerFeatures.SyncToolSpecification.builder()
            .tool(tool)
            .callHandler { exchange: McpSyncServerExchange, request: McpSchema.CallToolRequest ->
                runCatching {
                    when (val result = handler(exchange, request.arguments())) {
                        // The surface goes to the MCP App in _meta, which hosts keep from the model;
                        // the model gets only the gist, the view shows the details
                        is StepOutcome -> {
                            val surface = result.surface.takeIf { it.isNotEmpty() }
                            if (surface == null) {
                                callToolResult(objectMapper, result.result, emptyList())
                            } else {
                                callToolResult(
                                    objectMapper,
                                    McpAppSupport.shortenedForView(result.result),
                                    emptyList(),
                                    McpAppSupport.a2uiMeta(surface),
                                )
                            }
                        }
                        is ConversationSnapshot -> callToolResult(
                            objectMapper,
                            if (McpAppSupport.supportsApps(exchange)) McpAppSupport.shortenedForView(result) else result,
                            emptyList(),
                        )
                        else -> callToolResult(objectMapper, result, emptyList())
                    }
                }.getOrElse { exception ->
                    McpSchema.CallToolResult.builder()
                        .addTextContent(exception.message ?: "Tool execution failed.")
                        .isError(true)
                        .build()
                }
            }
            .build()

    private fun tool(
        name: String,
        title: String,
        description: String,
        properties: Map<String, Any>,
        required: List<String>,
        outputSchema: Map<String, Any>? = null,
        annotations: McpSchema.ToolAnnotations,
        meta: Map<String, Any>? = null,
    ): McpSchema.Tool {
        val inputSchema = mapOf(
            "type" to "object",
            "properties" to properties,
            "required" to required,
            "additionalProperties" to false,
        )
        return McpSchema.Tool.builder(name, inputSchema)
            .title(title)
            .description(description)
            .apply { outputSchema?.let(::outputSchema) }
            .annotations(annotations)
            .apply { meta?.let(::meta) }
            .build()
    }

    private fun stringProperty(description: String): Map<String, Any> = mapOf(
        "type" to "string",
        "description" to description,
    )

    private fun nullableStringProperty(description: String): Map<String, Any> = mapOf(
        "type" to listOf("string", "null"),
        "description" to description,
    )

    private fun requiredStringArg(arguments: Map<String, Any?>, name: String): String =
        (arguments[name] as? String)?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Missing required argument '$name'.")

    private fun optionalStringArg(arguments: Map<String, Any?>, name: String): String? =
        (arguments[name] as? String)?.takeIf { it.isNotBlank() }

    private fun callToolResult(
        objectMapper: ObjectMapper,
        result: Any,
        extraContent: List<McpSchema.Content>,
        meta: Map<String, Any>? = null,
    ): McpSchema.CallToolResult {
        val json = objectMapper.writeValueAsString(result)
        val structuredContent = objectMapper.readValue(json, Any::class.java)
        return McpSchema.CallToolResult.builder()
            .addTextContent(json)
            .apply { extraContent.forEach(::addContent) }
            .structuredContent(structuredContent)
            .apply { meta?.let(::meta) }
            .isError(false)
            .build()
    }
}
