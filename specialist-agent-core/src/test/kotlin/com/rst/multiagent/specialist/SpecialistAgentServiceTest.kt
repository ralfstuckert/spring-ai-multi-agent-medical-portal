package com.rst.multiagent.specialist

import com.rst.multiagent.shared.A2AEnvelope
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
import org.springframework.ai.agent.ResumeState
import org.springframework.ai.agent.RunIdentification
import org.springframework.ai.agent.checkpoint.CheckpointStore
import tools.jackson.databind.json.JsonMapper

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
        val service = newService(specialty, doctorLabel, providerAName, providerBName, JsonTextCheckpointStore())
        fun say(text: String): AgentReply = service.handle(A2AEnvelope(specialty, text))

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
        val store = JsonTextCheckpointStore()
        // Every message is handled by a new service, like after a restart
        fun say(text: String): AgentReply = newService(store = store).handle(A2AEnvelope("restart", text))

        assertTrue(say("Morgen Zahnarzt in Berlin").assistantMessage.contains("4 Zahnarztoptionen"))
        assertEquals(WorkflowPhase.AWAITING_CONFIRMATION, say("2").workflowState.phase)
        assertEquals("BOOK-B-1", say("ja").booking?.reference)
        assertEquals("restart", store.rows.keys.single())
    }

    @Test
    fun `books another option from the same list after a booking`() {
        val service = newService()
        fun say(text: String): AgentReply = service.handle(A2AEnvelope("rebook", text))

        say("Morgen Zahnarzt in Berlin")
        say("1")
        assertEquals("BOOK-A-1", say("ja").booking?.reference)
        assertEquals(WorkflowPhase.AWAITING_CONFIRMATION, say("4").workflowState.phase)
        assertEquals("BOOK-B-2", say("ja").booking?.reference)
    }

    @Test
    fun `stays at the current step on unclear input`() {
        val service = newService()
        fun say(text: String): AgentReply = service.handle(A2AEnvelope("unclear", text))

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
