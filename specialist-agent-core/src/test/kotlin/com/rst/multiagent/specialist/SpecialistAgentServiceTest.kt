package com.rst.multiagent.specialist

import com.rst.multiagent.shared.A2aProtocol
import com.rst.multiagent.shared.AgentReply
import com.rst.multiagent.shared.AppointmentSearchRequest
import com.rst.multiagent.shared.BookingConfirmation
import com.rst.multiagent.shared.RecommendationOption
import com.rst.multiagent.shared.SearchResponse
import com.rst.multiagent.shared.WorkflowPhase
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import org.a2aproject.sdk.spec.Part
import org.a2aproject.sdk.spec.TextPart
import org.springframework.ai.agent.InteractionRequiredException
import org.springframework.ai.agent.ResumeState
import org.springframework.ai.agent.RunIdentification
import org.springframework.ai.agent.checkpoint.CheckpointStore
import tools.jackson.databind.json.JsonMapper
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

class SpecialistAgentServiceTest {

    @ParameterizedTest
    @CsvSource(
        "dentist, Zahnarzt, Praxisverbund Zahn Nord, Praxisverbund Zahn Süd",
        "ophthalmologist, Augenarzt, Augenzentrum Nord, Augenzentrum Süd",
    )
    fun `searches aggregated providers selects and books an appointment`(
        specialty: String,
        doctorLabel: String,
        providerAName: String,
        providerBName: String,
    ) {
        val client = TaskClient { newService(specialty, doctorLabel, providerAName, providerBName, it) }
        fun say(text: String): AgentReply = client.say(text)

        val searchReply = say("Morgen $doctorLabel in Berlin")
        assertEquals(WorkflowPhase.SEARCH_RESULTS_READY, searchReply.workflowState.phase)
        assertEquals(listOf("A-1", "B-1", "A-2", "B-2"), searchReply.recommendations.map { it.id })
        assertEquals("$specialty-provider-a", searchReply.recommendations.first().providerId)
        assertTrue(searchReply.assistantMessage.contains("4 ${doctorLabel}termine in 4 Praxen"))
        assertTrue(searchReply.assistantMessage.contains(providerAName))

        val selectionReply = say("1")
        assertEquals(WorkflowPhase.AWAITING_CONFIRMATION, selectionReply.workflowState.phase)
        assertTrue(selectionReply.assistantMessage.contains(providerAName))

        val bookingReply = say("ja")
        assertEquals(WorkflowPhase.BOOKED, bookingReply.workflowState.phase)
        assertEquals("BOOK-A-1", bookingReply.booking?.reference)
        assertEquals("$specialty-provider-a", bookingReply.booking?.providerId)
    }

    @Test
    fun `continues the dialog after a restart`() {
        val client = TaskClient(newServicePerMessage = true) { newService(store = it) }

        assertTrue(client.say("Morgen Zahnarzt in Berlin").assistantMessage.contains("4 Zahnarzttermine"))
        assertEquals(WorkflowPhase.AWAITING_CONFIRMATION, client.say("2").workflowState.phase)
        val taskId = client.taskId
        assertEquals(setOf(taskId), client.store.rows.keys)
        assertEquals("BOOK-B-1", client.say("ja").booking?.reference)
        // The completed run no longer needs its snapshot
        assertTrue(client.store.rows.isEmpty())
    }

    @Test
    fun `starts a new dialog after a booking`() {
        val client = TaskClient { newService(store = it) }

        client.say("Morgen Zahnarzt in Berlin")
        client.say("1")
        assertEquals("BOOK-A-1", client.say("ja").booking?.reference)
        assertEquals(null, client.taskId)

        val next = client.say("4")
        assertEquals(WorkflowPhase.COLLECTING_REQUIREMENTS, next.workflowState.phase)
        assertTrue(next.assistantMessage.startsWith("Mir fehlen noch: Stadt, Datum."))
    }

    @Test
    fun `stays at the current step on unclear input`() {
        val client = TaskClient { newService(store = it) }
        fun say(text: String): AgentReply = client.say(text)

        assertTrue(say("Hallo").assistantMessage.startsWith("Mir fehlen noch: Stadt, Datum."))
        assertTrue(say("in Berlin").assistantMessage.startsWith("Mir fehlen noch: Datum."))
        say("2027-01-15")
        repeat(3) { assertTrue(say("keine Ahnung").assistantMessage.startsWith("Ich konnte keine Option zuordnen.")) }
        say("1")
        repeat(3) { assertTrue(say("vielleicht").assistantMessage.startsWith("Bitte bestätige")) }
        val declined = say("nein")
        assertEquals(WorkflowPhase.SEARCH_RESULTS_READY, declined.workflowState.phase)
        assertEquals(4, declined.recommendations.size)
    }

    @Test
    fun `lists the options by practice, the one with the earliest option first`() {
        val client = TaskClient { newService(store = it, clients = practices()) }

        val reply = client.say("2027-01-15 Zahnarzt in Berlin")

        assertEquals((1..12).map { "X-$it" }, reply.recommendations.map { it.id })
        assertEquals(
            """
            Ich habe 12 Zahnarzttermine in 3 Praxen gefunden:
            Praxis Eins | Kasse | Verbund A
              1. 15.01.2027, 09:10 Uhr
              2. 15.01.2027, 09:50 Uhr
              3. 15.01.2027, 14:00 Uhr
              4. 15.01.2027, 15:20 Uhr
            Praxis Zwei | Kasse | Verbund A
              5. 15.01.2027, 09:30 Uhr
              6. 15.01.2027, 11:00 Uhr
              7. 15.01.2027, 12:00 Uhr
              8. 15.01.2027, 13:00 Uhr
            Praxis Drei | Kasse | Verbund B
              9. 15.01.2027, 10:20 Uhr
              10. 15.01.2027, 14:00 Uhr
              11. 15.01.2027, 16:00 Uhr
              12. 15.01.2027, 17:00 Uhr
            Wähle bitte eine Optionsnummer oder Uhrzeit.
            """.trimIndent(),
            reply.assistantMessage,
        )
    }

    @Test
    fun `asks for the practice if several are free at the named time`() {
        val client = TaskClient { newService(store = it, clients = practices()) }
        client.say("2027-01-15 Zahnarzt in Berlin")

        val ambiguous = client.say("14:00")
        assertEquals(WorkflowPhase.SEARCH_RESULTS_READY, ambiguous.workflowState.phase)
        assertEquals(null, ambiguous.workflowState.context["selectedOptionId"])
        assertEquals(
            "Um 14:00 Uhr haben mehrere Praxen frei: Praxis Eins (Nummer 3) oder Praxis Drei (Nummer 10). Welche soll es sein?",
            ambiguous.assistantMessage,
        )
        assertEquals("X-10", client.say("10").workflowState.context["selectedOptionId"])
    }

    @Test
    fun `does not take a time nobody offers as number`() {
        val client = TaskClient { newService(store = it, clients = practices()) }
        client.say("2027-01-15 Zahnarzt in Berlin")

        val reply = client.say("10 Uhr")
        assertEquals(WorkflowPhase.SEARCH_RESULTS_READY, reply.workflowState.phase)
        assertTrue(reply.assistantMessage.startsWith("Um 10:00 Uhr ist kein Termin frei."))
    }

    /** X-1 at 09:10 in Praxis Eins is held; an empty [held] means back to the list. */
    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        textBlock = """
            X-2                             | X-2 | Ich habe X-2
            2                               | X-2 | Ich habe X-2
            ja, aber lieber 15:20           | X-4 | Ich habe X-4
            ja, 15:20 statt 09:10           | X-4 | Ich habe X-4
            nein, lieber 9:50               | X-2 | Ich habe X-2
            lieber 14:00                    | X-3 | Ich habe X-3
            um 11 Uhr                       | X-6 | Ich habe X-6
            ja, aber um 16:45               | X-1 | Um 16:45 Uhr ist kein Termin frei.
            nein                            |     | Alles klar.
            ja, ach nein, doch nicht        |     | Alles klar.
            lieber im Januar                | X-1 | Bitte bestätige
            ja, aber lieber im Januar       | X-1 | Ich habe noch nichts gebucht. Vorgemerkt ist Praxis Eins am 15.01.2027, 09:10 Uhr.
            ja, am 27.1. um 09:10           | X-1 | Ich habe noch nichts gebucht.
            ja, aber die Praxis ist weit    | X-1 | Ich habe noch nichts gebucht.
            vielleicht                      | X-1 | Bitte bestätige""",
    )
    fun `changes, keeps or drops the held option without booking`(message: String, held: String?, answer: String) {
        val clients = practices()
        val client = TaskClient { newService(store = it, clients = clients) }
        client.say("2027-01-15 Zahnarzt in Berlin")
        client.say("1")

        val reply = client.say(message)

        assertTrue(reply.assistantMessage.startsWith(answer), reply.assistantMessage)
        assertEquals(held, reply.workflowState.context["selectedOptionId"])
        assertEquals(if (held == null) WorkflowPhase.SEARCH_RESULTS_READY else WorkflowPhase.AWAITING_CONFIRMATION, reply.workflowState.phase)
        assertTrue(clients.all { it.booked.isEmpty() })
    }

    @Test
    fun `keeps the held option while a time fits several other practices`() {
        val client = TaskClient { newService(store = it, clients = practices()) }
        client.say("2027-01-15 Zahnarzt in Berlin")
        client.say("11 Uhr")

        val reply = client.say("ja, aber 14:00")
        assertTrue(reply.assistantMessage.startsWith("Um 14:00 Uhr haben mehrere Praxen frei"))
        assertEquals("X-6", reply.workflowState.context["selectedOptionId"])
    }

    @ParameterizedTest
    @ValueSource(strings = ["ja", "Ja!", "jawohl", "bitte buchen", "Bestätige ich", "confirm", "mach das", "ja, den um 09:10", "ja, X-1", "ja, die 1", "ja doch", "ja, am 15.1.", "ja, am Freitag um 09:10"])
    fun `books the held option once the patient agrees`(message: String) {
        val clients = practices()
        val client = TaskClient { newService(store = it, clients = clients) }
        client.say("2027-01-15 Zahnarzt in Berlin")
        client.say("1")

        assertEquals("BOOK-X-1", client.say(message).booking?.reference)
        assertEquals(listOf("X-1"), clients.flatMap { it.booked })
    }

    @Test
    fun `books after asking back`() {
        val clients = practices()
        val client = TaskClient { newService(store = it, clients = clients) }
        client.say("2027-01-15 Zahnarzt in Berlin")
        client.say("1")

        val question = client.say("ja, aber lieber im Januar")
        assertEquals(1, question.assistantMessage.lines().size)
        assertTrue(clients.all { it.booked.isEmpty() })
        assertEquals("BOOK-X-1", client.say("ja").booking?.reference)
    }

    @Test
    fun `books the option changed to after a restart`() {
        val client = TaskClient(newServicePerMessage = true) { newService(store = it, clients = practices()) }
        client.say("2027-01-15 Zahnarzt in Berlin")
        client.say("1")
        client.say("15:20")

        assertEquals("BOOK-X-4", client.say("ja").booking?.reference)
    }

    @Test
    fun `rejects a database schema that is not a plain name`() {
        assertThrows<IllegalArgumentException> {
            properties("dentist", "Zahnarzt").copy(databaseSchema = "dentist; DROP TABLE x")
        }
    }

    @ParameterizedTest
    @ValueSource(ints = [-1, 360])
    fun `rejects a hue outside of the color circle`(hue: Int) {
        assertThrows<IllegalArgumentException> { properties("dentist", "Zahnarzt").copy(accentHue = hue) }
    }

    @Test
    fun `takes a short answer and a correction before the search`() {
        val reader = TestReader()
        val client = TaskClient { newService(store = it, reader = reader) }

        assertTrue(client.say("Zahnarzt in Berlin").assistantMessage.startsWith("Mir fehlen noch: Datum."))
        val reply = client.say("morgen, aber doch lieber in Hamburg")

        assertEquals("Hamburg", reply.workflowState.context["city"])
        assertEquals("2026-12-24", reply.workflowState.context["appointmentDate"])
        assertEquals(WorkflowPhase.SEARCH_RESULTS_READY, reply.workflowState.phase)
    }

    @Test
    fun `asks for another date if the named one is over and keeps the city`() {
        val client = TaskClient { newService(store = it) }

        val question = client.say("Zahnarzt in Berlin am 2026-12-01")
        assertTrue(question.assistantMessage.startsWith("Der 01.12.2026 ist schon vorbei. Mir fehlen noch: Datum."))
        assertEquals(WorkflowPhase.COLLECTING_REQUIREMENTS, question.workflowState.phase)
        assertTrue(question.recommendations.isEmpty())

        val reply = client.say("morgen")
        assertEquals("Berlin", reply.workflowState.context["city"])
        assertEquals("2026-12-24", reply.workflowState.context["appointmentDate"])
    }

    @Test
    fun `searches for today`() {
        val client = TaskClient { newService(store = it) }

        assertEquals(WorkflowPhase.SEARCH_RESULTS_READY, client.say("Berlin 2026-12-23").workflowState.phase)
    }

    @Test
    fun `asks to send the message again if it cannot be read`() {
        val reader = TestReader()
        val client = TaskClient { newService(store = it, reader = reader) }
        client.say("Zahnarzt in Berlin")

        reader.down = true
        val failed = client.say("morgen")
        assertTrue(failed.assistantMessage.contains("Bitte schicke sie noch einmal"))
        assertEquals(WorkflowPhase.COLLECTING_REQUIREMENTS, failed.workflowState.phase)

        reader.down = false
        val reply = client.say("morgen")
        assertEquals("Berlin", reply.workflowState.context["city"])
        assertEquals(WorkflowPhase.SEARCH_RESULTS_READY, reply.workflowState.phase)
    }

    @Test
    fun `selects changes and books without the language model`() {
        val reader = TestReader()
        val client = TaskClient { newService(store = it, reader = reader) }
        client.say("Morgen Zahnarzt in Berlin")
        reader.down = true

        client.say("1")
        client.say("nein")
        client.say("A-2")
        assertEquals("BOOK-A-2", client.say("ja").booking?.reference)
        assertEquals(listOf("Morgen Zahnarzt in Berlin"), reader.messages)
    }

    private fun newService(
        specialty: String = "dentist",
        doctorLabel: String = "Zahnarzt",
        providerAName: String = "Praxisverbund Zahn Nord",
        providerBName: String = "Praxisverbund Zahn Süd",
        store: CheckpointStore = JsonTextCheckpointStore(),
        reader: SearchRequestReader = TestReader(),
        clients: List<ProviderCatalogClient> = listOf(
            TestProviderClient("$specialty-provider-a", providerAName, listOf("A-1" to "09:00", "A-2" to "12:00")),
            TestProviderClient("$specialty-provider-b", providerBName, listOf("B-1" to "10:00", "B-2" to "15:00")),
        ),
    ) = SpecialistAgentService(
        properties = properties(specialty, doctorLabel),
        providerCatalog = object : ProviderCatalog {
            override val clients = clients
        },
        checkpointStore = store,
        searchRequestReader = reader,
        clock = Clock.fixed(Instant.parse("2026-12-23T12:00:00Z"), ZoneOffset.UTC),
    )

    /** Stands in for the language model; null once it is [down]. */
    private class TestReader : SearchRequestReader {
        var down = false
        val messages = mutableListOf<String>()

        override fun read(message: String, known: SearchDetails, today: LocalDate): SearchDetails? {
            messages += message
            if (down) return null
            val isoDate = Regex("\\d{4}-\\d{2}-\\d{2}").find(message)?.let { LocalDate.parse(it.value) }
            return SearchDetails(
                city = listOf("Berlin", "Hamburg").firstOrNull { it in message },
                date = isoDate ?: today.plusDays(1).takeIf { message.contains("morgen", ignoreCase = true) },
            )
        }
    }

    /** Three practices of two providers with twelve options, two of them at 14:00. */
    private fun practices() = listOf(
        TestProviderClient(
            "provider-b",
            "Verbund B",
            listOf("X-9" to "10:20", "X-10" to "14:00", "X-11" to "16:00", "X-12" to "17:00"),
        ) { "Praxis Drei" },
        TestProviderClient(
            "provider-a",
            "Verbund A",
            listOf(
                "X-5" to "09:30", "X-6" to "11:00", "X-7" to "12:00", "X-8" to "13:00",
                "X-4" to "15:20", "X-1" to "09:10", "X-2" to "09:50", "X-3" to "14:00",
            ),
        ) { id -> if (id in setOf("X-1", "X-2", "X-3", "X-4")) "Praxis Eins" else "Praxis Zwei" },
    )

    private fun properties(specialty: String, doctorLabel: String) = SpecialistAgentProperties(
        agentName = "$specialty-agent-service",
        specialty = specialty,
        doctorLabel = doctorLabel,
        databaseSchema = specialty,
        providers = emptyList(),
    )

    private class TestProviderClient(
        override val providerId: String,
        override val providerName: String,
        private val options: List<Pair<String, String>>,
        /** Names the practice of an option; null for a provider that names none. */
        private val practice: ((String) -> String)? = null,
    ) : ProviderCatalogClient {
        val booked = mutableListOf<String>()

        override fun search(request: AppointmentSearchRequest): SearchResponse = SearchResponse(
            options.map { (id, time) ->
                RecommendationOption(
                    id = id,
                    title = practice?.invoke(id) ?: "Praxis $id",
                    description = "Checkup",
                    start = "${request.appointmentDate} $time",
                    priceLabel = "Kasse",
                    practiceId = practice?.invoke(id).orEmpty(),
                )
            },
        )

        override fun book(optionId: String): BookingConfirmation {
            booked += optionId
            return BookingConfirmation("BOOK-$optionId", "Booked $optionId")
        }
    }

    /**
     * Plays the A2A client and server around the dialog: starts a run per task, resumes
     * it while the task waits for input, and starts a new task once a run completed.
     */
    private class TaskClient(
        private val newServicePerMessage: Boolean = false,
        private val serviceFactory: (CheckpointStore) -> SpecialistAgentService,
    ) {
        val store = JsonTextCheckpointStore()
        private var service = serviceFactory(store)
        var taskId: String? = null
            private set

        fun say(text: String): AgentReply {
            if (newServicePerMessage) {
                service = serviceFactory(store)
            }
            val parts: List<Part<*>> = listOf(TextPart(text, null))
            val waitingTask = taskId
            return try {
                val artifacts = if (waitingTask != null) {
                    service.dialog.resumeResult(RunIdentification(CONTEXT_ID, waitingTask), parts).output()
                } else {
                    service.dialog.result(parts, RunIdentification(CONTEXT_ID, UUID.randomUUID().toString())).output()
                }
                taskId = null
                A2aProtocol.readReply(artifacts.last().parts())
            } catch (interruption: InteractionRequiredException) {
                taskId = interruption.runId.runId()
                @Suppress("UNCHECKED_CAST")
                A2aProtocol.readReply(interruption.payload as List<Part<*>>)
            }
        }

        companion object {
            const val CONTEXT_ID = "conversation-1"
        }
    }

    /** Keeps snapshots only as JSON text, like the database column does. */
    private class JsonTextCheckpointStore : CheckpointStore {
        private val jsonMapper = JsonMapper.builder().build()
        val rows = mutableMapOf<String, String>()

        override fun save(runId: RunIdentification, snapshot: ResumeState) {
            rows[runId.runId()] = jsonMapper.writeValueAsString(snapshot)
        }

        override fun getLatestSnapshot(runId: RunIdentification): ResumeState? =
            rows[runId.runId()]?.let { jsonMapper.readValue(it, ResumeState::class.java) }

        override fun delete(runId: RunIdentification) {
            rows.remove(runId.runId())
        }
    }
}
