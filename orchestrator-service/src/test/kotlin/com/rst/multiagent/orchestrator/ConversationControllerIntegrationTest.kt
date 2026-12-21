package com.rst.multiagent.orchestrator

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import com.rst.multiagent.shared.A2AEnvelope
import com.rst.multiagent.shared.A2aSdkSupport
import com.rst.multiagent.shared.AgentReply
import com.rst.multiagent.shared.ConversationStatus
import com.rst.multiagent.shared.RecommendationOption
import com.rst.multiagent.shared.WorkflowPhase
import com.rst.multiagent.shared.WorkflowState
import io.a2a.spec.AgentCard
import io.modelcontextprotocol.client.McpClient
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport
import io.modelcontextprotocol.spec.McpSchema
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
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
                A2aSdkSupport.standardAgentCard(
                    name = "dentist-agent-service",
                    description = "Dentist specialist",
                    url = "http://dentist.test/",
                    skills = emptyList(),
                ),
                A2aSdkSupport.standardAgentCard(
                    name = "ophthalmologist-agent-service",
                    description = "Ophthalmologist specialist",
                    url = "http://ophthalmologist.test/",
                    skills = emptyList(),
                ),
            )

            override fun send(agentName: String, envelope: A2AEnvelope): AgentReply = AgentReply(
                assistantMessage = "Delegated to $agentName for message: ${envelope.latestUserMessage}",
                workflowState = WorkflowState(route = agentName, phase = WorkflowPhase.SEARCH_RESULTS_READY),
                recommendations = listOf(
                    RecommendationOption("X-1", "Demo Option", "Beschreibung", "2026-03-22 09:00", "99 EUR"),
                ),
            )
        }
    }
}
