package com.rst.multiagent.dentistmock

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
class DentistMcpMockIntegrationTest(
    @LocalServerPort private val port: Int,
) {
    private val objectMapper = jacksonObjectMapper()

    @Test
    fun `lists tools and serves deterministic dentist provider b results`() {
        newClient().use { client ->
            val tools = client.listTools().tools()
            val toolNames = tools.map { it.name() }.toSet()
            val searchTool = tools.first { it.name() == "search_dentist_appointments" }
            val bookTool = tools.first { it.name() == "book_dentist_appointment" }
            assertTrue(toolNames.contains("search_dentist_appointments"))
            assertTrue(toolNames.contains("book_dentist_appointment"))
            assertEquals("object", searchTool.outputSchema()?.get("type"))
            assertEquals("object", bookTool.outputSchema()?.get("type"))

            val searchResponse = callTool(
                client = client,
                toolName = "search_dentist_appointments",
                arguments = mapOf(
                    "city" to "Berlin",
                    "appointmentDate" to "2026-03-23",
                ),
                responseType = SearchResponse::class.java,
            )

            assertEquals(2, searchResponse.options.size)
            assertEquals("dentist-provider-b", searchResponse.options.first().providerId)

            val booking = callTool(
                client = client,
                toolName = "book_dentist_appointment",
                arguments = mapOf("optionId" to "DPB-1"),
                responseType = BookingConfirmation::class.java,
            )

            assertEquals("DEN-PROV-B-DPB-1", booking.reference)
            assertEquals("dentist-provider-b", booking.providerId)
        }
    }

    private fun newClient(): McpSyncClient =
        McpClient.sync(
            HttpClientStreamableHttpTransport.builder("http://localhost:$port/mcp").build(),
        )
            .clientInfo(McpSchema.Implementation("dentist-provider-b-test", "Dentist Provider B Test", "1.0.0"))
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
