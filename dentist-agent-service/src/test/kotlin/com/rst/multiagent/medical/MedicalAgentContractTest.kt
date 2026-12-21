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
import org.a2aproject.sdk.spec.A2AClientException
import org.a2aproject.sdk.spec.Task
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
class DentistAgentContractTest(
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

        assertEquals("dentist-agent-service", card.name())
        val supportedInterface = card.supportedInterfaces().single()
        assertEquals("HTTP+JSON", supportedInterface.protocolBinding())
        assertEquals("1.0", supportedInterface.protocolVersion())
        assertEquals(baseUrl, supportedInterface.url())

        val extension = card.capabilities().extensions()!!.single()
        assertEquals(A2ui.EXTENSION_URI, extension.uri())
        assertEquals(false, extension.required())
        assertEquals(A2ui.agentCapabilities, extension.params())
    }

    @Test
    fun `adds no surface to a reply unless the message announces a renderer`() {
        A2aRestClient(A2aRestClient.discover(baseUrl)).use { client ->
            val plain = client.send("Morgen Zahnarzt in Berlin", "contract-dentist-plain")
            val ui = client.send("Morgen Zahnarzt in Berlin", "contract-dentist-ui", ui = true)

            assertEquals(emptyList<Any>(), A2aProtocol.readSurface(plain))
            assertEquals(A2aProtocol.text(plain.status().message()!!.parts()), A2aProtocol.text(ui.status().message()!!.parts()))
            assertEquals(A2aProtocol.readReply(plain), A2aProtocol.readReply(ui))
            assertEquals("appointment-${ui.id()}", surfaceId(ui))
        }
    }

    @Test
    fun `describes each step of the dialog as surface`() {
        A2aRestClient(A2aRestClient.discover(baseUrl)).use { client ->
            val missing = client.send("Zahnarzt bitte", "contract-dentist-steps", ui = true)
            assertEquals(listOf("Text"), components(missing).map { it["component"] }.distinct().filter { it != "Column" })
            assertEquals(emptyList<Any>(), buttons(missing))

            val search = client.send("Morgen in Berlin", "contract-dentist-steps", missing.id(), ui = true)
            assertEquals(
                listOf(
                    "select_option" to mapOf("number" to 1, "message" to "Ich wähle Option 1."),
                    "select_option" to mapOf("number" to 2, "message" to "Ich wähle Option 2."),
                ),
                buttons(search),
            )
            assertEquals(2, components(search).count { it["component"] == "Card" })

            val selection = client.send("2", "contract-dentist-steps", search.id(), ui = true)
            assertEquals(
                listOf(
                    "confirm_booking" to mapOf("message" to "Ja, bitte buchen."),
                    "decline_booking" to mapOf("message" to "Bitte nicht buchen, ich möchte eine andere Option."),
                ),
                buttons(selection),
            )
            assertTrue(texts(selection).any { "Süd" in it })

            val booking = client.send("ja", "contract-dentist-steps", search.id(), ui = true)
            assertEquals(TaskState.TASK_STATE_COMPLETED, booking.status().state())
            assertEquals(emptyList<Any>(), buttons(booking))
            assertTrue(texts(booking).any { "BOOK-DEN-B-1" in it })
        }
    }

    @Test
    fun `treats a click like the equivalent input`() {
        A2aRestClient(A2aRestClient.discover(baseUrl)).use { client ->
            val search = client.send("Morgen Zahnarzt in Berlin", "contract-dentist-click", ui = true)
            val surface = surfaceId(search)

            // A click that does not fit the step acts like typing "ja"
            val misplaced = client.sendAction(A2ui.Action("confirm_booking", emptyMap()), surface, "contract-dentist-click", search.id())
            val typed = client.send("Morgen Zahnarzt in Berlin", "contract-dentist-typed")
            val typedMisplaced = client.send("ja", "contract-dentist-typed", typed.id())
            assertEquals(A2aProtocol.readReply(typedMisplaced), A2aProtocol.readReply(misplaced))
            assertEquals(1, buttons(misplaced).count { it.first == "select_option" && it.second["number"] == 1 })

            val selection = client.sendAction(A2ui.Action("select_option", mapOf("number" to 2)), surface, "contract-dentist-click", search.id())
            assertEquals("DEN-B-1", A2aProtocol.readReply(selection).workflowState.context["selectedOptionId"])

            val booking = client.sendAction(A2ui.Action("confirm_booking", emptyMap()), surface, "contract-dentist-click", search.id())
            assertEquals(TaskState.TASK_STATE_COMPLETED, booking.status().state())
            assertEquals("BOOK-DEN-B-1", A2aProtocol.readReply(booking).booking?.reference)
        }
    }

    private fun createSurface(task: Task): Map<*, *> =
        A2aProtocol.readSurface(task).single()["createSurface"] as Map<*, *>

    private fun surfaceId(task: Task) = createSurface(task)["surfaceId"] as String

    @Suppress("UNCHECKED_CAST")
    private fun components(task: Task): List<Map<String, Any?>> {
        val surface = createSurface(task)
        assertEquals(A2ui.BASIC_CATALOG_ID, surface["catalogId"])
        return surface["components"] as List<Map<String, Any?>>
    }

    private fun texts(task: Task): List<String> =
        components(task).filter { it["component"] == "Text" }.map { it["text"] as String }

    private fun buttons(task: Task): List<Pair<String, Map<*, *>>> =
        components(task).filter { it["component"] == "Button" }.map { button ->
            val event = (button["action"] as Map<*, *>)["event"] as Map<*, *>
            // JSON numbers may come back as floating point
            event["name"] as String to (event["context"] as Map<*, *>).mapValues { (_, v) -> if (v is Number) v.toInt() else v }
        }

    @Test
    fun `runs the dialog as a task that completes with the booking`() {
        A2aRestClient(A2aRestClient.discover(baseUrl)).use { client ->
            val search = client.send("Morgen Zahnarzt in Berlin", "contract-dentist")
            assertEquals(TaskState.TASK_STATE_INPUT_REQUIRED, search.status().state())
            assertEquals("contract-dentist", search.contextId())
            assertTrue(A2aProtocol.readReply(search).recommendations.any { it.id == "DEN-A-1" })

            val selection = client.send("1", "contract-dentist", search.id())
            assertEquals(search.id(), selection.id())
            assertEquals(WorkflowPhase.AWAITING_CONFIRMATION, A2aProtocol.readReply(selection).workflowState.phase)

            val booking = client.send("ja", "contract-dentist", search.id())
            assertEquals(TaskState.TASK_STATE_COMPLETED, booking.status().state())
            assertEquals("BOOK-DEN-A-1", A2aProtocol.readReply(booking).booking?.reference)

            // After the booking a new task begins
            val next = client.send("2", "contract-dentist")
            assertNotEquals(search.id(), next.id())
            assertEquals(TaskState.TASK_STATE_INPUT_REQUIRED, next.status().state())
            assertTrue(A2aProtocol.readReply(next).assistantMessage.startsWith("Mir fehlen noch: Stadt, Datum."))
        }
    }

    @Test
    fun `rejects a message for an unknown task`() {
        A2aRestClient(A2aRestClient.discover(baseUrl)).use { client ->
            assertThrows(A2AClientException::class.java) {
                client.send("1", "contract-dentist-unknown", "no-such-task")
            }
        }
    }

    @TestConfiguration
    class TestConfig {

        @Bean
        @Primary
        fun testProviderCatalog(): ProviderCatalog = object : ProviderCatalog {
            override val clients = listOf(
                TestProviderClient("dentist-provider-a", "Praxisverbund Zahn Nord", "DEN-A-1", "11:00"),
                TestProviderClient("dentist-provider-b", "Praxisverbund Zahn Süd", "DEN-B-1", "12:00"),
            )
        }
    }

    private class TestProviderClient(
        override val providerId: String,
        override val providerName: String,
        private val optionId: String,
        private val time: String,
    ) : ProviderCatalogClient {

        override fun search(request: AppointmentSearchRequest): SearchResponse = SearchResponse(
            listOf(RecommendationOption(optionId, "Praxis", "Checkup", "${request.appointmentDate} $time", "Kasse")),
        )

        override fun book(optionId: String): BookingConfirmation = BookingConfirmation("BOOK-$optionId", "Booked")
    }
}
