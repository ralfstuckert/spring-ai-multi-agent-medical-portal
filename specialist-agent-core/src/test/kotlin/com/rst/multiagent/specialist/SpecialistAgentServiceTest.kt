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
        val service = SpecialistAgentService(
            properties = properties(specialty, doctorLabel),
            providerCatalog = object : ProviderCatalog {
                override val clients = listOf(
                    TestProviderClient("$specialty-provider-a", providerAName, listOf("A-1" to "09:00", "A-2" to "12:00")),
                    TestProviderClient("$specialty-provider-b", providerBName, listOf("B-1" to "10:00", "B-2" to "15:00")),
                )
            },
            sessionRepository = InMemorySessionRepository(),
        )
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
    fun `rejects a database schema that is not a plain name`() {
        assertThrows<IllegalArgumentException> {
            properties("dentist", "Zahnarzt").copy(databaseSchema = "dentist; DROP TABLE x")
        }
    }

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

    private class InMemorySessionRepository : SpecialistSessionRepository {
        private val sessions = mutableMapOf<String, SpecialistSession>()

        override fun findByConversationId(conversationId: String): SpecialistSession? = sessions[conversationId]

        override fun save(conversationId: String, session: SpecialistSession): SpecialistSession {
            sessions[conversationId] = session
            return session
        }
    }
}
