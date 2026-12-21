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
import org.a2aproject.sdk.spec.Part
import org.a2aproject.sdk.spec.TextPart
import org.springframework.ai.agent.InteractionRequiredException
import org.springframework.ai.agent.ResumeState
import org.springframework.ai.agent.RunIdentification
import org.springframework.ai.agent.checkpoint.CheckpointStore
import tools.jackson.databind.json.JsonMapper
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
        assertTrue(searchReply.assistantMessage.contains("4 ${doctorLabel}optionen"))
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

        assertTrue(client.say("Morgen Zahnarzt in Berlin").assistantMessage.contains("4 Zahnarztoptionen"))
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
    fun `rejects a database schema that is not a plain name`() {
        assertThrows<IllegalArgumentException> {
            properties("dentist", "Zahnarzt").copy(databaseSchema = "dentist; DROP TABLE x")
        }
    }

    private fun newService(
        specialty: String = "dentist",
        doctorLabel: String = "Zahnarzt",
        providerAName: String = "Praxisverbund Zahn Nord",
        providerBName: String = "Praxisverbund Zahn Süd",
        store: CheckpointStore = JsonTextCheckpointStore(),
    ) = SpecialistAgentService(
        properties = properties(specialty, doctorLabel),
        providerCatalog = object : ProviderCatalog {
            override val clients = listOf(
                TestProviderClient("$specialty-provider-a", providerAName, listOf("A-1" to "09:00", "A-2" to "12:00")),
                TestProviderClient("$specialty-provider-b", providerBName, listOf("B-1" to "10:00", "B-2" to "15:00")),
            )
        },
        checkpointStore = store,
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
    ) : ProviderCatalogClient {

        override fun search(request: AppointmentSearchRequest): SearchResponse = SearchResponse(
            options.map { (id, time) ->
                RecommendationOption(id, "Praxis $id", "Checkup", "${request.appointmentDate} $time", "Kasse")
            },
        )

        override fun book(optionId: String): BookingConfirmation = BookingConfirmation("BOOK-$optionId", "Booked $optionId")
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
