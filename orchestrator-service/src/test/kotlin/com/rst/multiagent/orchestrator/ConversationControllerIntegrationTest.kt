package com.rst.multiagent.orchestrator

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.convertValue
import com.fasterxml.jackson.module.kotlin.readValue
import com.rst.multiagent.shared.A2ui
import com.rst.multiagent.shared.AgentReply
import com.rst.multiagent.shared.ConversationMessage
import com.rst.multiagent.shared.ConversationSnapshot
import com.rst.multiagent.shared.ConversationStatus
import com.rst.multiagent.shared.MessageRole
import com.rst.multiagent.shared.RecommendationOption
import com.rst.multiagent.shared.WorkflowPhase
import com.rst.multiagent.shared.WorkflowState
import io.modelcontextprotocol.client.McpClient
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport
import io.modelcontextprotocol.spec.McpSchema
import org.a2aproject.sdk.spec.AgentCard
import org.a2aproject.sdk.spec.AgentInterface
import org.a2aproject.sdk.spec.TransportProtocol
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.client.RestClient

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ConversationControllerIntegrationTest(
    @LocalServerPort private val port: Int,
    @Autowired private val conversationRepository: ConversationRepository,
) {
    private val objectMapper = jacksonObjectMapper()

    @Test
    fun `creates conversation and routes via rest endpoint`() {
        val client = RestClient.create("http://localhost:$port")

        val conversation = client.post()
            .uri("/api/conversations")
            .retrieve()
            .body(Map::class.java)

        val conversationId = conversation?.get("conversationId") as String
        assertNotNull(conversationId)
        assertEquals(false, conversation.containsKey("version"))

        val response = client.post()
            .uri("/api/conversations/$conversationId/messages")
            .contentType(MediaType.APPLICATION_JSON)
            .body("""{"userMessage":"Ich brauche morgen einen Zahnarzttermin in Berlin"}""")
            .retrieve()
            .body(Map::class.java)

        assertEquals("dentist-agent-service", response?.get("route"))
        assertEquals(ConversationStatus.ACTIVE.name, response?.get("status"))
    }

    @Test
    fun `continues the waiting task of the agent until the booking completes it`() {
        val conversationId = newConversation()
        val calls = TestConfig.callsOf(conversationId)

        say(conversationId, "Zahnarzt morgen in Berlin")
        // A clarification in between keeps the waiting task
        say(conversationId, "hm")
        say(conversationId, "Zahnarzt Option 1")
        val booked = say(conversationId, "Zahnarzt ja buchen")
        say(conversationId, "Zahnarzt noch ein Termin")

        assertEquals(listOf(null, "task-1", "task-1", null), calls.map { it.taskId })
        assertEquals(ConversationStatus.COMPLETED.name, booked?.get("status"))
        assertEquals(WorkflowPhase.BOOKED.name, booked?.get("workflowPhase"))
    }

    @Test
    fun `starts a new task when the routing changes the agent`() {
        val conversationId = newConversation()
        val calls = TestConfig.callsOf(conversationId)

        say(conversationId, "Zahnarzt morgen in Berlin")
        say(conversationId, "Lieber Augenarzt morgen in Berlin")
        say(conversationId, "Augenarzt Option 1")
        say(conversationId, "Doch Zahnarzt")

        assertEquals(
            listOf(
                "dentist-agent-service" to null,
                "ophthalmologist-agent-service" to null,
                "ophthalmologist-agent-service" to "task-2",
                "dentist-agent-service" to null,
            ),
            calls.map { it.agentName to it.taskId },
        )
    }

    private val restClient get() = RestClient.create("http://localhost:$port")

    private fun newConversation(): String =
        restClient.post().uri("/api/conversations").retrieve().body(Map::class.java)?.get("conversationId") as String

    private fun say(conversationId: String, text: String): Map<*, *>? = restClient.post()
        .uri("/api/conversations/$conversationId/messages")
        .contentType(MediaType.APPLICATION_JSON)
        .body(mapOf("userMessage" to text))
        .retrieve()
        .body(Map::class.java)

    @Test
    fun `serves root health text for connector checks`() {
        val client = RestClient.create("http://localhost:$port")

        val body = client.get()
            .uri("/")
            .retrieve()
            .body(String::class.java)

        assertTrue(body.orEmpty().contains("orchestrator-mcp-server"))
        assertTrue(body.orEmpty().contains("/mcp"))
    }

    @Test
    fun `answers chatgpt style mcp preflight and lists tools`() {
        val client = RestClient.builder()
            .baseUrl("http://localhost:$port")
            .build()

        val preflight = client.method(HttpMethod.OPTIONS)
            .uri("/mcp/actions")
            .header(HttpHeaders.ORIGIN, "https://chatgpt.com")
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
            .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "content-type,mcp-session-id,mcp-protocol-version")
            .retrieve()
            .toBodilessEntity()

        assertTrue(preflight.statusCode.is2xxSuccessful)
        assertEquals("https://chatgpt.com", preflight.headers.getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
        assertTrue(preflight.headerValue(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS).contains("post"))
        assertTrue(preflight.headerValue(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS).contains("mcp-session-id"))

        val initializeResponse = client.post()
            .uri("/mcp")
            .header(HttpHeaders.ORIGIN, "https://chatgpt.com")
            .header(HttpHeaders.ACCEPT, "application/json, text/event-stream")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                """
                {
                  "jsonrpc": "2.0",
                  "id": "initialize-1",
                  "method": "initialize",
                  "params": {
                    "protocolVersion": "2025-06-18",
                    "capabilities": {},
                    "clientInfo": {
                      "name": "conversation-controller-integration-test",
                      "version": "1.0.0"
                    }
                  }
                }
                """.trimIndent(),
            )
            .retrieve()
            .toEntity(String::class.java)

        assertTrue(initializeResponse.statusCode.is2xxSuccessful)
        assertEquals("https://chatgpt.com", initializeResponse.headers.getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
        assertTrue(initializeResponse.headerValue(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS).contains("mcp-session-id"))

        val initializePayload = initializeResponse.jsonRpcPayload()
        val initializeResult = initializePayload["result"] as Map<*, *>
        val protocolVersion = initializeResult["protocolVersion"] as String
        val serverInfo = initializeResult["serverInfo"] as Map<*, *>
        assertEquals("orchestrator-mcp-server", serverInfo["name"])

        val sessionId = initializeResponse.headers.getFirst("Mcp-Session-Id")
            ?: initializeResponse.headers.getFirst("MCP-Session-Id")

        val initializedResponse = client.post()
            .uri("/mcp")
            .headers { headers ->
                headers.set(HttpHeaders.ORIGIN, "https://chatgpt.com")
                headers.set(HttpHeaders.ACCEPT, "application/json, text/event-stream")
                headers.contentType = MediaType.APPLICATION_JSON
                headers.set("MCP-Protocol-Version", protocolVersion)
                sessionId?.let { headers.set("Mcp-Session-Id", it) }
            }
            .body("""{"jsonrpc":"2.0","method":"notifications/initialized"}""")
            .retrieve()
            .toBodilessEntity()

        assertTrue(initializedResponse.statusCode.is2xxSuccessful)

        val toolsResponse = client.post()
            .uri("/mcp")
            .headers { headers ->
                headers.set(HttpHeaders.ORIGIN, "https://chatgpt.com")
                headers.set(HttpHeaders.ACCEPT, "application/json, text/event-stream")
                headers.contentType = MediaType.APPLICATION_JSON
                headers.set("MCP-Protocol-Version", protocolVersion)
                sessionId?.let { headers.set("Mcp-Session-Id", it) }
            }
            .body("""{"jsonrpc":"2.0","id":"tools-1","method":"tools/list","params":{}}""")
            .retrieve()
            .toEntity(String::class.java)

        assertTrue(toolsResponse.statusCode.is2xxSuccessful)

        val toolsPayload = toolsResponse.jsonRpcPayload()
        val tools = ((toolsPayload["result"] as Map<*, *>)["tools"] as List<Map<String, Any?>>)
        val toolNames = tools.mapNotNull { it["name"] as? String }.toSet()
        val conversationStepTool = tools.first { it["name"] == "conversation_step" }
        val stateTool = tools.first { it["name"] == "get_conversation_state" }
        val cancelTool = tools.first { it["name"] == "cancel_conversation" }
        val stateAnnotations = stateTool["annotations"] as Map<*, *>
        val stateOutputSchema = stateTool["outputSchema"] as Map<*, *>
        val stateOutputProperties = stateOutputSchema["properties"] as Map<*, *>
        val conversationStepDescription = conversationStepTool["description"] as String
        val stateDescription = stateTool["description"] as String
        val cancelDescription = cancelTool["description"] as String

        assertTrue(toolNames.contains("conversation_step"))
        assertTrue(toolNames.contains("get_conversation_state"))
        assertTrue(toolNames.contains("cancel_conversation"))
        assertTrue(conversationStepDescription.contains("medical services portal"))
        assertTrue(stateDescription.contains("medical services portal"))
        assertTrue(cancelDescription.contains("medical services portal"))
        assertTrue(!conversationStepDescription.contains("travel", ignoreCase = true))
        assertTrue(!stateDescription.contains("travel", ignoreCase = true))
        assertTrue(!cancelDescription.contains("travel", ignoreCase = true))
        assertEquals(true, stateAnnotations["readOnlyHint"])
        assertEquals("object", stateOutputSchema["type"])
        assertTrue(stateOutputProperties.containsKey("conversationId"))
        assertTrue(stateOutputProperties.containsKey("messages"))

        val conversation = client.post()
            .uri("/api/conversations")
            .retrieve()
            .body(Map::class.java)

        val conversationId = conversation?.get("conversationId") as String

        val stateResponse = client.post()
            .uri("/mcp")
            .headers { headers ->
                headers.set(HttpHeaders.ORIGIN, "https://chatgpt.com")
                headers.set(HttpHeaders.ACCEPT, "application/json, text/event-stream")
                headers.contentType = MediaType.APPLICATION_JSON
                headers.set("MCP-Protocol-Version", protocolVersion)
                sessionId?.let { headers.set("Mcp-Session-Id", it) }
            }
            .body(
                """
                {
                  "jsonrpc": "2.0",
                  "id": "call-1",
                  "method": "tools/call",
                  "params": {
                    "name": "get_conversation_state",
                    "arguments": {
                      "conversationId": "$conversationId"
                    }
                  }
                }
                """.trimIndent(),
            )
            .retrieve()
            .toEntity(String::class.java)

        assertTrue(stateResponse.statusCode.is2xxSuccessful)

        val statePayload = stateResponse.jsonRpcPayload()
        val stateResult = statePayload["result"] as Map<*, *>
        val structuredContent = stateResult["structuredContent"] as Map<*, *>

        assertEquals(conversationId, structuredContent["conversationId"])
        assertEquals(false, structuredContent.containsKey("version"))
    }

    @Test
    fun `reports failed mcp tool calls as readable error results`() {
        val transport = HttpClientStreamableHttpTransport.builder("http://localhost:$port/mcp").build()

        McpClient.sync(transport).build().use { client ->
            client.initialize()

            val result = client.callTool(
                McpSchema.CallToolRequest.builder("get_conversation_state")
                    .arguments(mapOf("conversationId" to "unknown-id"))
                    .build(),
            )

            assertEquals(true, result.isError())
            val text = (result.content().single() as McpSchema.TextContent).text()
            assertTrue(text.contains("unknown-id"))
        }
    }

    @Test
    fun `serves the appointment view as MCP App`() {
        mcpClient(apps = true).use { client ->
            val resource = client.listResources().resources().single { it.uri() == McpAppSupport.RESOURCE_URI }
            assertEquals("text/html;profile=mcp-app", resource.mimeType())
            val page = client.readResource(resource).contents().single() as McpSchema.TextResourceContents
            assertEquals("text/html;profile=mcp-app", page.mimeType())
            assertTrue(page.text().contains("<a2ui-surface") || page.text().contains("a2ui-surface"))

            val tools = client.listTools().tools().associateBy { it.name() }
            val stepMeta = tools.getValue("conversation_step").meta()
            assertEquals(McpAppSupport.RESOURCE_URI, (stepMeta["ui"] as Map<*, *>)["resourceUri"])
            assertEquals(McpAppSupport.RESOURCE_URI, stepMeta["openai/outputTemplate"])
            assertEquals(listOf("app"), (tools.getValue("conversation_action").meta()["ui"] as Map<*, *>)["visibility"])
        }
    }

    @Test
    fun `adds the surface of the agent only for a client that shows MCP Apps`() {
        mcpClient(apps = false).use { client ->
            val result = step(client, "Zahnarzt morgen in Berlin")
            val conversationId = (result.structuredContent() as Map<*, *>)["conversationId"] as String

            assertTrue(result.content().single() is McpSchema.TextContent)
            assertEquals(null, result.meta()?.get(McpAppSupport.A2UI_META_KEY))
            assertEquals(false, TestConfig.callsOf(conversationId).single().ui)
            // Without the view the model gets the full reply with the options
            assertEquals(
                "Delegated to dentist-agent-service for message: Zahnarzt morgen in Berlin:\n1. Demo Option",
                (result.structuredContent() as Map<*, *>)["assistantMessage"],
            )
            assertTrue(lastMessage(client, "get_conversation_state", conversationId).endsWith("1. Demo Option"))
        }
        mcpClient(apps = true).use { client ->
            val result = step(client, "Zahnarzt morgen in Berlin")
            val conversationId = (result.structuredContent() as Map<*, *>)["conversationId"] as String

            assertEquals(true, TestConfig.callsOf(conversationId).single().ui)
            assertEquals("appointment-task-1", surfaceId(result))
            // With the view the model gets only the first line and a note on the view, in text and structured content
            val shortened = "Delegated to dentist-agent-service for message: Zahnarzt morgen in Berlin. ${McpAppSupport.VIEW_NOTE}"
            assertEquals(shortened, (result.structuredContent() as Map<*, *>)["assistantMessage"])
            val text: Map<String, Any?> = objectMapper.readValue((result.content().first() as McpSchema.TextContent).text())
            assertEquals(shortened, text["assistantMessage"])
            // So does the history, from which the model would list the options as well
            assertEquals(shortened, lastMessage(client, "get_conversation_state", conversationId))
            // A client without the view still reads the full reply
            mcpClient(apps = false).use { other ->
                assertTrue(lastMessage(other, "get_conversation_state", conversationId).endsWith("1. Demo Option"))
            }
            assertEquals(shortened, lastMessage(client, "cancel_conversation", conversationId))
        }
    }

    @Test
    fun `shortens only replies of several lines in the history for a view`() {
        val snapshot = ConversationSnapshot(
            conversationId = "c",
            messages = listOf(
                ConversationMessage(MessageRole.USER, "Morgen\nZahnarzt"),
                ConversationMessage(MessageRole.ASSISTANT, "Ich habe 2 Termine gefunden:\n1. A\n2. B"),
                ConversationMessage(MessageRole.ASSISTANT, "Gebucht: Termin A Referenz: REF-A"),
            ),
        )

        assertEquals(
            listOf(
                "Morgen\nZahnarzt",
                "Ich habe 2 Termine gefunden. ${McpAppSupport.VIEW_NOTE}",
                "Gebucht: Termin A Referenz: REF-A",
            ),
            McpAppSupport.shortenedForView(snapshot).messages.map { it.text },
        )
    }

    /** The last reply in the history a tool returns; its text and structured content agree. */
    private fun lastMessage(client: io.modelcontextprotocol.client.McpSyncClient, tool: String, conversationId: String): String {
        val result = client.callTool(
            McpSchema.CallToolRequest.builder(tool).arguments(mapOf("conversationId" to conversationId)).build(),
        )
        fun last(snapshot: Map<*, *>) =
            (snapshot["messages"] as List<*>).map { it as Map<*, *> }.last { it["role"] == "ASSISTANT" }["text"] as String
        val text: Map<String, Any?> = objectMapper.readValue((result.content().first() as McpSchema.TextContent).text())
        assertEquals(last(text), last(result.structuredContent() as Map<*, *>))
        return last(text)
    }

    @Test
    fun `passes a click to the assigned agent without routing`() {
        mcpClient(apps = true).use { client ->
            val conversationId = (step(client, "Zahnarzt morgen in Berlin").structuredContent() as Map<*, *>)["conversationId"] as String

            val result = client.callTool(
                McpSchema.CallToolRequest.builder("conversation_action")
                    .arguments(
                        mapOf(
                            "conversationId" to conversationId,
                            "action" to "select_option",
                            "context" to mapOf("optionId" to "X-2"),
                            "surfaceId" to "appointment-task-1",
                        ),
                    )
                    .build(),
            )

            assertEquals(false, result.isError())
            assertEquals(
                TestConfig.AgentCall("dentist-agent-service", "action:select_option:{optionId=X-2}@appointment-task-1", "task-1", true),
                TestConfig.callsOf(conversationId).last(),
            )
            assertEquals("appointment-task-1", surfaceId(result))
            // The history shows the input the click stands for
            val state = client.callTool(
                McpSchema.CallToolRequest.builder("get_conversation_state").arguments(mapOf("conversationId" to conversationId)).build(),
            )
            val snapshot: Map<String, Any?> = objectMapper.readValue((state.content().first() as McpSchema.TextContent).text())
            val messages = snapshot["messages"] as List<*>
            assertEquals("X-2", (messages[messages.size - 2] as Map<*, *>)["text"])
        }
    }

    @Test
    fun `returns the last surface to a view that is loaded again`() {
        mcpClient(apps = true).use { client ->
            val conversationId = conversationId(step(client, "Zahnarzt morgen in Berlin"))
            click(client, conversationId, "select_option", mapOf("optionId" to "X-2"))
            val before = snapshot(conversationId)
            val calls = TestConfig.callsOf(conversationId).size

            val view = tool(client, "conversation_view", conversationId)

            assertEquals(false, view.isError())
            assertEquals("appointment-task-1", surfaceId(view))
            assertTrue(((view.structuredContent() as Map<*, *>)["assistantMessage"] as String).contains("optionId=X-2"))
            // Reading changes nothing and asks no agent
            assertEquals(before, snapshot(conversationId))
            assertEquals(calls, TestConfig.callsOf(conversationId).size)
            // The surface stays with the app
            assertEquals(false, before.toString().contains("createSurface"))
            val state = tool(client, "get_conversation_state", conversationId)
            assertEquals(null, state.meta()?.get(McpAppSupport.A2UI_META_KEY))
            assertEquals(false, (state.content().single() as McpSchema.TextContent).text().contains("createSurface"))

            // A clarification keeps the surface, the dialog of the agent still waits
            say(conversationId, "hm")
            assertEquals("appointment-task-1", surfaceId(tool(client, "conversation_view", conversationId)))
            // An answer without a surface clears it: the old one no longer fits
            say(conversationId, "Zahnarzt Option 1")
            val cleared = tool(client, "conversation_view", conversationId)
            assertEquals(false, cleared.isError())
            assertEquals(null, cleared.meta()?.get(McpAppSupport.A2UI_META_KEY))
        }
    }

    @Test
    fun `returns no surface for a conversation without one and fails for an unknown one`() {
        mcpClient(apps = true).use { client ->
            val view = tool(client, "conversation_view", newConversation())
            assertEquals(false, view.isError())
            assertEquals(null, view.meta()?.get(McpAppSupport.A2UI_META_KEY))
            assertEquals(true, tool(client, "conversation_view", "unknown").isError())

            val meta = client.listTools().tools().single { it.name() == "conversation_view" }.meta()
            assertEquals(listOf("app"), (meta["ui"] as Map<*, *>)["visibility"])
        }
    }

    @Test
    fun `answers a click after the booking with the booking`() {
        mcpClient(apps = true).use { client ->
            val conversationId = conversationId(step(client, "Zahnarzt morgen in Berlin"))
            // The fake agent books on "ja"
            val booked = click(client, conversationId, "ja")
            val before = snapshot(conversationId)
            val calls = TestConfig.callsOf(conversationId).size

            val late = click(client, conversationId, "select_option", mapOf("optionId" to "X-2"))

            assertEquals(ConversationStatus.COMPLETED.name, (late.structuredContent() as Map<*, *>)["status"])
            assertEquals(booked.structuredContent(), late.structuredContent())
            assertEquals(surfaceId(booked), surfaceId(late))
            assertEquals(before, snapshot(conversationId))
            assertEquals(calls, TestConfig.callsOf(conversationId).size)
            // A message in the chat still starts a new dialog
            assertEquals(ConversationStatus.ACTIVE.name, say(conversationId, "Zahnarzt noch ein Termin")?.get("status"))
        }
    }

    private fun conversationId(result: McpSchema.CallToolResult): String =
        (result.structuredContent() as Map<*, *>)["conversationId"] as String

    private fun tool(client: io.modelcontextprotocol.client.McpSyncClient, name: String, conversationId: String): McpSchema.CallToolResult =
        client.callTool(McpSchema.CallToolRequest.builder(name).arguments(mapOf("conversationId" to conversationId)).build())

    private fun click(
        client: io.modelcontextprotocol.client.McpSyncClient,
        conversationId: String,
        action: String,
        context: Map<String, Any?> = emptyMap(),
    ): McpSchema.CallToolResult = client.callTool(
        McpSchema.CallToolRequest.builder("conversation_action")
            .arguments(mapOf("conversationId" to conversationId, "action" to action, "context" to context))
            .build(),
    )

    /** The stored conversation; REST clients and the stream get this snapshot. */
    private fun snapshot(conversationId: String): ConversationSnapshot = conversationRepository.findById(conversationId)!!

    @Test
    fun `rejects a click before an agent is assigned`() {
        mcpClient(apps = true).use { client ->
            val result = client.callTool(
                McpSchema.CallToolRequest.builder("conversation_action")
                    .arguments(mapOf("conversationId" to newConversation(), "action" to "confirm_booking"))
                    .build(),
            )
            assertEquals(true, result.isError())
        }
    }

    private fun mcpClient(apps: Boolean): io.modelcontextprotocol.client.McpSyncClient {
        val capabilities = McpSchema.ClientCapabilities.builder()
            .apply {
                if (apps) {
                    extensions(mapOf(McpAppSupport.EXTENSION_ID to mapOf("mimeTypes" to listOf(McpAppSupport.RESOURCE_MIME_TYPE))))
                }
            }
            .build()
        val client = McpClient.sync(HttpClientStreamableHttpTransport.builder("http://localhost:$port/mcp").build())
            .capabilities(capabilities)
            .build()
        client.initialize()
        return client
    }

    private fun step(client: io.modelcontextprotocol.client.McpSyncClient, text: String): McpSchema.CallToolResult =
        client.callTool(McpSchema.CallToolRequest.builder("conversation_step").arguments(mapOf("userMessage" to text)).build())

    /**
     * Id of the A2UI surface in a tool result; the surface comes only in `_meta`, the content
     * the model reads holds only the reply.
     */
    private fun surfaceId(result: McpSchema.CallToolResult): String {
        assertTrue(result.content().single() is McpSchema.TextContent)
        val meta = result.meta()?.get(McpAppSupport.A2UI_META_KEY) as Map<*, *>
        val messages: List<Map<String, Any?>> = objectMapper.convertValue(meta["messages"]!!)
        return (messages.single()["createSurface"] as Map<*, *>)["surfaceId"] as String
    }

    private fun ResponseEntity<*>.headerValue(name: String): String =
        headers.getFirst(name).orEmpty().lowercase()

    private fun ResponseEntity<String>.jsonRpcPayload(): Map<String, Any?> {
        val payload = when {
            headers.contentType?.isCompatibleWith(MediaType.TEXT_EVENT_STREAM) == true ->
                body.orEmpty()
                    .lineSequence()
                    .filter { it.startsWith("data:") }
                    .map { it.removePrefix("data:").trim() }
                    .firstOrNull { it.isNotBlank() }
            else -> body
        }.orEmpty()

        return objectMapper.readValue(payload)
    }

    @TestConfiguration
    class TestConfig {

        @Bean
        @Primary
        fun fakeConversationAgentRouter(): ConversationAgentRouter = object : ConversationAgentRouter {
            override fun decide(
                snapshot: com.rst.multiagent.shared.ConversationSnapshot,
                availableAgents: List<AgentCard>,
            ): AgentRoutingDecision {
                val latestMessage = snapshot.messages.lastOrNull()?.text.orEmpty().lowercase()
                return when {
                    latestMessage.contains("zahnarzt") || latestMessage.contains("dentist") ->
                        AgentRoutingDecision(
                            action = RoutingAction.DELEGATE,
                            targetAgentName = "dentist-agent-service",
                        )

                    latestMessage.contains("augenarzt") || latestMessage.contains("ophthalm") || latestMessage.contains("auge") ->
                        AgentRoutingDecision(
                            action = RoutingAction.DELEGATE,
                            targetAgentName = "ophthalmologist-agent-service",
                        )

                    else ->
                        AgentRoutingDecision(
                            action = RoutingAction.ASK_CLARIFICATION,
                            assistantMessage = "Worum geht es genau?",
                        )
                }
            }
        }

        @Bean
        @Primary
        fun fakeA2aAgentClient(): A2aAgentClient = object : A2aAgentClient {
            override fun availableAgents(): List<AgentCard> = listOf(
                card("dentist-agent-service", "Dentist specialist", "http://dentist.test/"),
                card("ophthalmologist-agent-service", "Ophthalmologist specialist", "http://ophthalmologist.test/"),
            )

            override fun send(agentName: String, conversationId: String, message: String, taskId: String?, ui: Boolean): AgentTaskReply =
                reply(agentName, conversationId, message, taskId, ui)

            override fun sendAction(
                agentName: String,
                conversationId: String,
                action: A2ui.Action,
                surfaceId: String,
                taskId: String?,
            ): AgentTaskReply = reply(agentName, conversationId, "action:${action.name}:${action.context}@$surfaceId", taskId, ui = true)

            private fun reply(agentName: String, conversationId: String, message: String, taskId: String?, ui: Boolean): AgentTaskReply {
                val calls = callsOf(conversationId)
                calls += AgentCall(agentName, message, taskId, ui)
                val booked = message.contains("ja")
                val waitingTaskId = if (booked) null else taskId ?: "task-${calls.size}"
                return AgentTaskReply(
                    reply = AgentReply(
                        assistantMessage = "Delegated to $agentName for message: $message:\n1. Demo Option",
                        workflowState = WorkflowState(
                            route = agentName,
                            phase = if (booked) WorkflowPhase.BOOKED else WorkflowPhase.SEARCH_RESULTS_READY,
                        ),
                        recommendations = listOf(
                            RecommendationOption("X-1", "Demo Option", "Beschreibung", "2026-03-22 09:00", "99 EUR"),
                        ),
                    ),
                    waitingTaskId = waitingTaskId,
                    surface = if (ui) listOf(mapOf("version" to "1.0", "createSurface" to mapOf("surfaceId" to "appointment-$waitingTaskId"))) else emptyList(),
                )
            }
        }

        private fun card(name: String, description: String, url: String): AgentCard =
            AgentCard.builder()
                .name(name)
                .description(description)
                .version("0.1.0")
                .capabilities(org.a2aproject.sdk.spec.AgentCapabilities.builder().build())
                .defaultInputModes(listOf("text/plain"))
                .defaultOutputModes(listOf("text/plain"))
                .skills(emptyList())
                .supportedInterfaces(listOf(AgentInterface(TransportProtocol.HTTP_JSON.asString(), url, null, "1.0")))
                .build()

        data class AgentCall(val agentName: String, val message: String, val taskId: String?, val ui: Boolean = false)

        companion object {
            private val calls = java.util.concurrent.ConcurrentHashMap<String, MutableList<AgentCall>>()

            fun callsOf(conversationId: String): MutableList<AgentCall> =
                calls.computeIfAbsent(conversationId) { java.util.Collections.synchronizedList(mutableListOf()) }
        }
    }
}
