package com.rst.multiagent.eyemock

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.rst.multiagent.shared.BookingConfirmation
import com.rst.multiagent.shared.SearchResponse
import io.modelcontextprotocol.client.McpClient
import io.modelcontextprotocol.client.McpSyncClient
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport
import io.modelcontextprotocol.spec.McpSchema
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EyeMcpMockIntegrationTest(
    @LocalServerPort private val port: Int,
) {
    private val objectMapper = jacksonObjectMapper()

    @Test
    fun `lists tools and serves deterministic ophthalmologist provider a results`() {
        newClient().use { client ->
            val tools = client.listTools().tools()
            val toolNames = tools.map { it.name() }.toSet()
            val searchTool = tools.first { it.name() == "search_ophthalmologist_appointments" }
            val bookTool = tools.first { it.name() == "book_ophthalmologist_appointment" }
            assertTrue(toolNames.contains("search_ophthalmologist_appointments"))
            assertTrue(toolNames.contains("book_ophthalmologist_appointment"))
            assertEquals("object", searchTool.outputSchema()?.get("type"))
            assertEquals("object", bookTool.outputSchema()?.get("type"))

            val searchResponse = callTool(
                client = client,
                toolName = "search_ophthalmologist_appointments",
                arguments = mapOf(
                    "city" to "Berlin",
                    "appointmentDate" to "2026-03-23",
                ),
                responseType = SearchResponse::class.java,
            )

            assertEquals(2, searchResponse.options.size)
            assertEquals("ophthalmologist-provider-a", searchResponse.options.first().providerId)

            val booking = callTool(
                client = client,
                toolName = "book_ophthalmologist_appointment",
                arguments = mapOf("optionId" to "OPA-1"),
                responseType = BookingConfirmation::class.java,
            )

            assertEquals("OPH-PROV-A-OPA-1", booking.reference)
            assertEquals("ophthalmologist-provider-a", booking.providerId)
        }
    }

    private fun newClient(): McpSyncClient =
        McpClient.sync(
            HttpClientStreamableHttpTransport.builder("http://localhost:$port/mcp").build(),
        )
            .clientInfo(McpSchema.Implementation("ophthalmologist-provider-a-test", "Ophthalmologist Provider A Test", "1.0.0"))
            .build()
            .apply { initialize() }

    private fun <T : Any> callTool(
        client: McpSyncClient,
        toolName: String,
        arguments: Map<String, Any>,
        responseType: Class<T>,
    ): T {
        val result = client.callTool(McpSchema.CallToolRequest(toolName, arguments))
        return objectMapper.convertValue(result.structuredContent(), responseType)
    }
}
