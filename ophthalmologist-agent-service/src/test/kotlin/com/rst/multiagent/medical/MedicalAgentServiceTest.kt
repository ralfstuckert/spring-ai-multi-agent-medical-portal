package com.rst.multiagent.medical

import com.rst.multiagent.shared.A2AEnvelope
import com.rst.multiagent.shared.AppointmentSearchRequest
import com.rst.multiagent.shared.BookingConfirmation
import com.rst.multiagent.shared.ConversationChannel
import com.rst.multiagent.shared.RecommendationOption
import com.rst.multiagent.shared.SearchResponse
import com.rst.multiagent.shared.WorkflowPhase
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OphthalmologistAgentServiceTest {

    private val service = OphthalmologistAgentService(
        properties = OphthalmologistAgentProperties(),
        ophthalmologistCatalogClients = listOf(
            object : OphthalmologistCatalogClient {
                override val providerId: String = "ophthalmologist-provider-a"
                override val providerName: String = "Augenzentrum Nord"

                override fun search(request: AppointmentSearchRequest): SearchResponse = SearchResponse(
                    listOf(
                        RecommendationOption("OPH-A-1", "Ophthalmologist A1", "A", "${request.appointmentDate} 08:30", "Kasse"),
                        RecommendationOption("OPH-A-2", "Ophthalmologist A2", "B", "${request.appointmentDate} 13:15", "Kasse"),
                    ),
                )

                override fun book(optionId: String): BookingConfirmation =
                    BookingConfirmation("BOOK-$optionId", "Booked $optionId")
            },
            object : OphthalmologistCatalogClient {
                override val providerId: String = "ophthalmologist-provider-b"
                override val providerName: String = "Augenzentrum Süd"

                override fun search(request: AppointmentSearchRequest): SearchResponse = SearchResponse(
                    listOf(
                        RecommendationOption("OPH-B-1", "Ophthalmologist B1", "C", "${request.appointmentDate} 10:45", "Privat"),
                        RecommendationOption("OPH-B-2", "Ophthalmologist B2", "D", "${request.appointmentDate} 17:10", "Kasse/Privat"),
                    ),
                )

                override fun book(optionId: String): BookingConfirmation =
                    BookingConfirmation("BOOK-$optionId", "Booked $optionId")
            },
        ),
        sessionRepository = object : OphthalmologistSessionRepository {
            private val sessions = mutableMapOf<String, OphthalmologistSession>()

            override fun findByConversationId(conversationId: String): OphthalmologistSession? = sessions[conversationId]

            override fun save(conversationId: String, session: OphthalmologistSession): OphthalmologistSession {
                sessions[conversationId] = session
                return session
            }
        },
    )

    @Test
    fun `searches aggregated providers selects and books an ophthalmologist appointment`() {
        val searchReply = service.handle(
            A2AEnvelope(
                conversationId = "ophthalmologist-1",
                latestUserMessage = "Morgen Augenarzt in Berlin",
                channel = ConversationChannel.REST,
            ),
        )
        assertEquals(WorkflowPhase.SEARCH_RESULTS_READY, searchReply.workflowState.phase)
        assertEquals(4, searchReply.recommendations.size)
        assertEquals("ophthalmologist-provider-a", searchReply.recommendations.first().providerId)
        assertTrue(searchReply.assistantMessage.contains("Augenzentrum Nord"))

        val selectionReply = service.handle(
            A2AEnvelope(
                conversationId = "ophthalmologist-1",
                latestUserMessage = "1",
                channel = ConversationChannel.REST,
            ),
        )
        assertEquals(WorkflowPhase.AWAITING_CONFIRMATION, selectionReply.workflowState.phase)
        assertTrue(selectionReply.assistantMessage.contains("Augenzentrum Nord"))

        val bookingReply = service.handle(
            A2AEnvelope(
                conversationId = "ophthalmologist-1",
                latestUserMessage = "ja",
                channel = ConversationChannel.REST,
            ),
        )
        assertEquals(WorkflowPhase.BOOKED, bookingReply.workflowState.phase)
        assertEquals("BOOK-OPH-A-1", bookingReply.booking?.reference)
        assertEquals("ophthalmologist-provider-a", bookingReply.booking?.providerId)
    }
}
