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

class DentistAgentServiceTest {

    private val service = DentistAgentService(
        properties = DentistAgentProperties(),
        dentistCatalogClients = listOf(
            object : DentistCatalogClient {
                override val providerId: String = "dentist-provider-a"
                override val providerName: String = "Praxisverbund Zahn Nord"

                override fun search(request: AppointmentSearchRequest): SearchResponse = SearchResponse(
                    listOf(
                        RecommendationOption("DEN-A-1", "Dentist A1", "A", "${request.appointmentDate} 09:00", "Kasse"),
                        RecommendationOption("DEN-A-2", "Dentist A2", "B", "${request.appointmentDate} 12:00", "Kasse"),
                    ),
                )

                override fun book(optionId: String): BookingConfirmation =
                    BookingConfirmation("BOOK-$optionId", "Booked $optionId")
            },
            object : DentistCatalogClient {
                override val providerId: String = "dentist-provider-b"
                override val providerName: String = "Praxisverbund Zahn Süd"

                override fun search(request: AppointmentSearchRequest): SearchResponse = SearchResponse(
                    listOf(
                        RecommendationOption("DEN-B-1", "Dentist B1", "C", "${request.appointmentDate} 10:00", "Privat"),
                        RecommendationOption("DEN-B-2", "Dentist B2", "D", "${request.appointmentDate} 15:00", "Kasse/Privat"),
                    ),
                )

                override fun book(optionId: String): BookingConfirmation =
                    BookingConfirmation("BOOK-$optionId", "Booked $optionId")
            },
        ),
        sessionRepository = object : DentistSessionRepository {
            private val sessions = mutableMapOf<String, DentistSession>()

            override fun findByConversationId(conversationId: String): DentistSession? = sessions[conversationId]

            override fun save(conversationId: String, session: DentistSession): DentistSession {
                sessions[conversationId] = session
                return session
            }
        },
    )

    @Test
    fun `searches aggregated providers selects and books a dentist appointment`() {
        val searchReply = service.handle(
            A2AEnvelope(
                conversationId = "dentist-1",
                latestUserMessage = "Morgen Zahnarzt in Berlin",
                channel = ConversationChannel.REST,
            ),
        )
        assertEquals(WorkflowPhase.SEARCH_RESULTS_READY, searchReply.workflowState.phase)
        assertEquals(4, searchReply.recommendations.size)
        assertEquals("dentist-provider-a", searchReply.recommendations.first().providerId)
        assertTrue(searchReply.assistantMessage.contains("Praxisverbund Zahn Nord"))

        val selectionReply = service.handle(
            A2AEnvelope(
                conversationId = "dentist-1",
                latestUserMessage = "1",
                channel = ConversationChannel.REST,
            ),
        )
        assertEquals(WorkflowPhase.AWAITING_CONFIRMATION, selectionReply.workflowState.phase)
        assertTrue(selectionReply.assistantMessage.contains("Praxisverbund Zahn Nord"))

        val bookingReply = service.handle(
            A2AEnvelope(
                conversationId = "dentist-1",
                latestUserMessage = "ja",
                channel = ConversationChannel.REST,
            ),
        )
        assertEquals(WorkflowPhase.BOOKED, bookingReply.workflowState.phase)
        assertEquals("BOOK-DEN-A-1", bookingReply.booking?.reference)
        assertEquals("dentist-provider-a", bookingReply.booking?.providerId)
    }
}
