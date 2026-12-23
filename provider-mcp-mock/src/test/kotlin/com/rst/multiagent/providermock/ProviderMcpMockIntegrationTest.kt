package com.rst.multiagent.providermock

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.rst.multiagent.shared.BookingConfirmation
import com.rst.multiagent.shared.SearchResponse
import io.modelcontextprotocol.client.McpClient
import io.modelcontextprotocol.client.McpSyncClient
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport
import io.modelcontextprotocol.spec.McpSchema
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.boot.builder.SpringApplicationBuilder

class ProviderMcpMockIntegrationTest {

    private val objectMapper = jacksonObjectMapper()

    @ParameterizedTest
    @CsvSource(
        "dentist-a, dentist, dentist-provider-a, DPA-1, 09:10, DEN-PROV-A-DPA-1",
        "dentist-b, dentist, dentist-provider-b, DPB-1, 10:20, DEN-PROV-B-DPB-1",
        "ophthalmologist-a, ophthalmologist, ophthalmologist-provider-a, OPA-1, 08:30, OPH-PROV-A-OPA-1",
        "ophthalmologist-b, ophthalmologist, ophthalmologist-provider-b, OPB-1, 12:10, OPH-PROV-B-OPB-1",
    )
    fun `lists tools and serves deterministic results per profile`(
        profile: String,
        specialty: String,
        providerId: String,
        optionId: String,
        time: String,
        reference: String,
    ) {
        val searchToolName = "search_${specialty}_appointments"
        val bookToolName = "book_${specialty}_appointment"

        startMock(profile).use { context ->
            newClient(context.environment.getRequiredProperty("local.server.port")).use { client ->
                val tools = client.listTools().tools().associateBy { it.name() }
                assertEquals(setOf(searchToolName, bookToolName), tools.keys)
                assertTrue(tools.values.all { it.outputSchema()?.get("type") == "object" })

                val search = client.call<SearchResponse>(
                    searchToolName,
                    mapOf("city" to "Berlin", "appointmentDate" to "2026-03-23"),
                )
                assertEquals(search.options.size, search.options.map { it.id }.toSet().size)
                val practices = search.options.groupBy { it.practiceId }
                assertEquals(2, practices.size)
                assertTrue(practices.keys.none(String::isBlank))
                assertTrue(practices.values.all { it.size in 3..4 && it.map { slot -> slot.title }.toSet().size == 1 })
                assertTrue(search.options.all { it.address.endsWith(", Berlin") && it.address.length > ", Berlin".length })
                assertTrue(search.options.all { checkNotNull(it.durationMinutes) > 0 })
                assertEquals(optionId, search.options.first().id)
                assertEquals("2026-03-23 $time", search.options.first().start)
                assertEquals(providerId, search.options.first().providerId)

                val booking = client.call<BookingConfirmation>(bookToolName, mapOf("optionId" to optionId))
                assertEquals(reference, booking.reference)
                assertEquals(providerId, booking.providerId)
            }
        }
    }

    @Test
    fun `refuses to start without a provider profile`() {
        val exception = assertThrows<Exception> { startMock().close() }

        val messages = generateSequence<Throwable>(exception) { it.cause }.mapNotNull { it.message }
        assertTrue(messages.any { it.contains("Start the mock with one of the profiles") })
    }

    private fun startMock(vararg profiles: String) =
        SpringApplicationBuilder(ProviderMcpMockApplication::class.java)
            .profiles(*profiles)
            .run("--server.port=0")

    private fun newClient(port: String): McpSyncClient =
        McpClient.sync(HttpClientStreamableHttpTransport.builder("http://localhost:$port/mcp").build())
            .clientInfo(McpSchema.Implementation.builder("provider-mock-test", "1.0.0").build())
            .build()
            .apply { initialize() }

    private inline fun <reified T : Any> McpSyncClient.call(toolName: String, arguments: Map<String, Any>): T {
        val result = callTool(McpSchema.CallToolRequest.builder(toolName).arguments(arguments).build())
        return objectMapper.convertValue(result.structuredContent(), T::class.java)
    }
}
