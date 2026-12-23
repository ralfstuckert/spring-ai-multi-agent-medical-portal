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
            assertEquals(setOf("Text", "Icon", "Row", "Column"), components(missing).map { it["component"] }.toSet())
            assertTrue(heading(missing).startsWith("Mir fehlen noch: Stadt, Datum."))
            assertEquals(emptyList<Any>(), buttons(missing))

            val search = client.send("Morgen in Berlin", "contract-dentist-steps", missing.id(), ui = true)
            assertEquals(
                listOf("DEN-A-1", "DEN-A-2", "DEN-A-3", "DEN-A-4", "DEN-A-5", "DEN-B-1").map { slot(it) },
                buttons(search),
            )
            assertEquals(2, components(search).count { it["component"] == "Card" })
            assertEquals(listOf("11:00", "11:30", "13:00", "14:00", "15:00", "12:00"), buttonLabels(search))
            // A row of the basic catalog does not wrap, so five times take two rows
            assertEquals(listOf(4, 1, 1), components(search).filter { it["component"] == "Row" && "_slots_" in it["id"] as String }.map { (it["children"] as List<*>).size })
            val spoken = components(search).first { it["component"] == "Button" }["accessibility"] as Map<*, *>
            assertTrue((spoken["label"] as String).matches(Regex("Praxis, \\d{2}\\.\\d{2}\\.\\d{4}, 11:00 Uhr")))

            val decision = listOf("confirm_booking" to emptyMap<String, Any>(), "decline_booking" to emptyMap())
            val selection = client.send("2", "contract-dentist-steps", search.id(), ui = true)
            assertEquals(listOf("DEN-A-1", "DEN-A-3", "DEN-A-4", "DEN-A-5").map { slot(it) } + decision, buttons(selection))
            assertEquals(listOf("11:00", "13:00", "14:00", "15:00", "Termin buchen", "Andere Praxis"), buttonLabels(selection))
            assertEquals("### Passt dieser Termin?", heading(selection))
            assertTrue(A2aProtocol.text(selection.status().message()!!.parts()).startsWith("Ich habe DEN-A-2 bei"))
            assertTrue("Andere Zeiten" in texts(selection))
            assertTrue(texts(selection).any { "Nord" in it })

            // A question back says something new, so it leads the surface
            val unavailable = client.send("ja, aber um 16:45", "contract-dentist-steps", search.id(), ui = true)
            assertTrue(heading(unavailable).startsWith("### Um 16:45 Uhr ist kein Termin frei."))

            // The only time of its practice
            val single = client.send("12:00", "contract-dentist-steps", search.id(), ui = true)
            assertEquals(decision, buttons(single))
            assertTrue("Andere Zeiten" !in texts(single))

            val booking = client.send("ja", "contract-dentist-steps", search.id(), ui = true)
            assertEquals(TaskState.TASK_STATE_COMPLETED, booking.status().state())
            assertEquals(emptyList<Any>(), buttons(booking))
            assertTrue(texts(booking).any { "BOOK-DEN-B-1" in it })

            // Every step names the specialty and its color
            listOf(missing, search, selection, unavailable, booking).forEach { task ->
                val icon = components(task).single { it["id"] == "specialty" }
                assertEquals(mapOf("label" to "Zahnarzt"), icon["accessibility"])
                assertTrue(((icon["name"] as Map<*, *>)["svgPath"] as String).isNotBlank())
                assertEquals(185, accentHue(task))
            }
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
            assertEquals(1, buttons(misplaced).count { it == slot("DEN-A-1") })

            fun click(name: String, context: Map<String, Any?> = emptyMap()) =
                client.sendAction(A2ui.Action(name, context), surface, "contract-dentist-click", search.id())
            fun heldOption(task: Task) = A2aProtocol.readReply(task).workflowState.context["selectedOptionId"]

            assertEquals(null, heldOption(click("select_option")))
            assertEquals("DEN-A-3", heldOption(click("select_option", mapOf("optionId" to "DEN-A-3"))))
            assertEquals("DEN-A-1", heldOption(click("select_option", mapOf("optionId" to "DEN-A-1"))))
            val overview = click("decline_booking")
            assertEquals(null, heldOption(overview))
            assertEquals(6, buttons(overview).size)
            assertEquals("DEN-B-1", heldOption(click("select_option", mapOf("optionId" to "DEN-B-1"))))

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

    private fun accentHue(task: Task): Int {
        val extensions = (createSurface(task)["metadata"] as Map<*, *>)["extensions"] as Map<*, *>
        return (extensions[A2ui.ACCENT_HUE] as Number).toInt()
    }

    private fun heading(task: Task): String =
        components(task).single { it["id"] == "message" }["text"] as String

    private fun slot(optionId: String): Pair<String, Map<*, *>> = "select_option" to mapOf("optionId" to optionId)

    private fun buttonLabels(task: Task): List<String> {
        val texts = components(task).filter { it["component"] == "Text" }.associate { it["id"] to it["text"] as String }
        return components(task).filter { it["component"] == "Button" }.map { texts.getValue(it["child"]) }
    }

    private fun buttons(task: Task): List<Pair<String, Map<*, *>>> =
        components(task).filter { it["component"] == "Button" }.map { button ->
            val event = (button["action"] as Map<*, *>)["event"] as Map<*, *>
            event["name"] as String to event["context"] as Map<*, *>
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
                TestProviderClient("dentist-provider-a", "Praxisverbund Zahn Nord", "DEN-A-1" to "11:00", "DEN-A-2" to "11:30", "DEN-A-3" to "13:00", "DEN-A-4" to "14:00", "DEN-A-5" to "15:00"),
                TestProviderClient("dentist-provider-b", "Praxisverbund Zahn Süd", "DEN-B-1" to "12:00"),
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
