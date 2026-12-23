package com.rst.multiagent.medical

import com.rst.multiagent.shared.A2aProtocol
import com.rst.multiagent.shared.A2ui
import com.rst.multiagent.shared.A2aRestClient
import com.rst.multiagent.shared.AppointmentSearchRequest
import com.rst.multiagent.shared.BookingConfirmation
import com.rst.multiagent.shared.RecommendationOption
import com.rst.multiagent.shared.SearchResponse
import com.rst.multiagent.shared.WorkflowPhase
import com.rst.multiagent.specialist.ProviderCatalog
import com.rst.multiagent.specialist.ProviderCatalogClient
import com.rst.multiagent.specialist.SearchDetails
import com.rst.multiagent.specialist.SearchRequestReader
import org.a2aproject.sdk.spec.A2AClientException
import org.a2aproject.sdk.spec.TaskState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import java.net.ServerSocket

// The card names the URL of the agent, so the port is chosen before the context starts
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.DEFINED_PORT)
class OphthalmologistAgentContractTest(
    @LocalServerPort private val port: Int,
) {
    private val baseUrl = "http://localhost:$port"

    companion object {
        @JvmStatic
        @DynamicPropertySource
        fun serverPort(registry: DynamicPropertyRegistry) {
            val port = ServerSocket(0).use { it.localPort }
            registry.add("server.port") { port }
            registry.add("app.specialist.public-base-url") { "http://localhost:$port" }
        }
    }

    @Test
    fun `serves an A2A 1 0 agent card for HTTP+JSON`() {
        val card = A2aRestClient.discover(baseUrl)

        assertEquals("ophthalmologist-agent-service", card.name())
        val supportedInterface = card.supportedInterfaces().single()
        assertEquals("HTTP+JSON", supportedInterface.protocolBinding())
        assertEquals("1.0", supportedInterface.protocolVersion())
        assertEquals(baseUrl, supportedInterface.url())
        assertEquals(A2ui.EXTENSION_URI, card.capabilities().extensions()!!.single().uri())
    }

    @Test
    fun `books by clicks on the surfaces`() {
        A2aRestClient(A2aRestClient.discover(baseUrl)).use { client ->
            val search = client.send("Morgen Augenarzt in Berlin", "contract-eye-click", ui = true)
            val surfaceId = (A2aProtocol.readSurface(search).single()["createSurface"] as Map<*, *>)["surfaceId"] as String
            assertEquals("appointment-${search.id()}", surfaceId)
            val components = (A2aProtocol.readSurface(search).single()["createSurface"] as Map<*, *>)["components"] as List<*>
            assertEquals(2, components.count { (it as Map<*, *>)["component"] == "Card" })
            assertEquals(3, components.count { (it as Map<*, *>)["component"] == "Button" })

            val icon = components.map { it as Map<*, *> }.single { it["id"] == "specialty" }
            assertEquals(mapOf("label" to "Augenarzt"), icon["accessibility"])

            // The second time replaces the first one
            listOf("OPH-A-1", "OPH-A-2").forEach { optionId ->
                client.sendAction(A2ui.Action("select_option", mapOf("optionId" to optionId)), surfaceId, "contract-eye-click", search.id())
            }
            val booking = client.sendAction(A2ui.Action("confirm_booking", emptyMap()), surfaceId, "contract-eye-click", search.id())

            assertEquals(TaskState.TASK_STATE_COMPLETED, booking.status().state())
            assertTrue(A2aProtocol.readSurface(booking).isNotEmpty())
            assertEquals("BOOK-OPH-A-2", A2aProtocol.readReply(booking).booking?.reference)
        }
    }

    @Test
    fun `runs the dialog as a task that completes with the booking`() {
        A2aRestClient(A2aRestClient.discover(baseUrl)).use { client ->
            val search = client.send("Morgen Augenarzt in Berlin", "contract-ophthalmologist")
            assertEquals(TaskState.TASK_STATE_INPUT_REQUIRED, search.status().state())
            assertEquals("contract-ophthalmologist", search.contextId())
            assertTrue(A2aProtocol.readReply(search).recommendations.any { it.id == "OPH-A-1" })

            val selection = client.send("1", "contract-ophthalmologist", search.id())
            assertEquals(search.id(), selection.id())
            assertEquals(WorkflowPhase.AWAITING_CONFIRMATION, A2aProtocol.readReply(selection).workflowState.phase)

            val booking = client.send("ja", "contract-ophthalmologist", search.id())
            assertEquals(TaskState.TASK_STATE_COMPLETED, booking.status().state())
            assertEquals("BOOK-OPH-A-1", A2aProtocol.readReply(booking).booking?.reference)

            // After the booking a new task begins
            val next = client.send("2", "contract-ophthalmologist")
            assertNotEquals(search.id(), next.id())
            assertEquals(TaskState.TASK_STATE_INPUT_REQUIRED, next.status().state())
            assertTrue(A2aProtocol.readReply(next).assistantMessage.startsWith("Mir fehlen noch: Stadt, Datum."))
        }
    }

    @Test
    fun `rejects a message for an unknown task`() {
        A2aRestClient(A2aRestClient.discover(baseUrl)).use { client ->
            assertThrows(A2AClientException::class.java) {
                client.send("1", "contract-ophthalmologist-unknown", "no-such-task")
            }
        }
    }

    @TestConfiguration
    class TestConfig {

        /** Stands in for the language model. */
        @Bean
        @Primary
        fun testSearchRequestReader() = SearchRequestReader { message, _, today ->
            SearchDetails("Berlin".takeIf { it in message }, today.plusDays(1).takeIf { message.startsWith("Morgen") })
        }

        @Bean
        @Primary
        fun testProviderCatalog(): ProviderCatalog = object : ProviderCatalog {
            override val clients = listOf(
                TestProviderClient("ophthalmologist-provider-a", "Augenzentrum Nord", "OPH-A-1" to "11:00", "OPH-A-2" to "11:30"),
                TestProviderClient("ophthalmologist-provider-b", "Augenzentrum Süd", "OPH-B-1" to "12:00"),
            )
        }
    }

    private class TestProviderClient(
        override val providerId: String,
        override val providerName: String,
        /** Times of one practice by option ID. */
        private vararg val slots: Pair<String, String>,
    ) : ProviderCatalogClient {

        override fun search(request: AppointmentSearchRequest): SearchResponse = SearchResponse(
            slots.map { (id, time) ->
                RecommendationOption(id, "Praxis", "Checkup", "${request.appointmentDate} $time", "Kasse", practiceId = "praxis")
            },
        )

        override fun book(optionId: String): BookingConfirmation = BookingConfirmation("BOOK-$optionId", "Booked")
    }
}
