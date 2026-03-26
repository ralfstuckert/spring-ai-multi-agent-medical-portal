package com.rst.multiagent.medical

import com.rst.multiagent.shared.A2AEnvelope
import com.rst.multiagent.shared.A2aSdkSupport
import com.rst.multiagent.shared.AppointmentSearchRequest
import com.rst.multiagent.shared.BookingConfirmation
import com.rst.multiagent.shared.ConversationChannel
import com.rst.multiagent.shared.RecommendationOption
import com.rst.multiagent.shared.SearchResponse
import com.rst.multiagent.shared.WorkflowPhase
import com.rst.multiagent.shared.WorkflowState
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.test.web.server.LocalServerPort
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.web.client.RestClient

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DentistAgentContractTest(
    @LocalServerPort private val port: Int,
) {

    @Test
    fun `exposes agent card and standard send endpoint`() {
        val client = RestClient.create("http://localhost:$port")

        val card = client.get()
            .uri("/v1/card")
            .retrieve()
            .body(Map::class.java)
        assertEquals("dentist-agent-service", card?.get("name"))

        val response = client.post()
            .uri("/v1/message:send")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                A2aSdkSupport.toRestSendMessageRequestJson(
                    A2AEnvelope(
                        conversationId = "contract-dentist",
                        latestUserMessage = "Morgen Zahnarzt in Berlin",
                        workflowState = WorkflowState(phase = WorkflowPhase.ROUTING),
                        knownFacts = emptyList(),
                        channel = ConversationChannel.REST,
                    ),
                ),
            )
            .retrieve()
            .body(String::class.java)

        assertNotNull(response)
        assertTrue(response!!.contains("\"task\""))
    }

    @TestConfiguration
    class TestConfig {

        @Bean
        fun testProviderAClient(): DentistCatalogClient = object : DentistCatalogClient {
            override val providerId: String = "dentist-provider-a"
            override val providerName: String = "Praxisverbund Zahn Nord"

            override fun search(request: AppointmentSearchRequest): SearchResponse = SearchResponse(
                listOf(
                    RecommendationOption("DEN-A-1", "Dentist A", "Checkup", "${request.appointmentDate} 11:00", "Kasse"),
                    RecommendationOption("DEN-A-2", "Dentist A", "Checkup", "${request.appointmentDate} 13:00", "Kasse"),
                ),
            )

            override fun book(optionId: String): BookingConfirmation = BookingConfirmation("BOOK-$optionId", "Booked")
        }

        @Bean
        fun testProviderBClient(): DentistCatalogClient = object : DentistCatalogClient {
            override val providerId: String = "dentist-provider-b"
            override val providerName: String = "Praxisverbund Zahn Süd"

            override fun search(request: AppointmentSearchRequest): SearchResponse = SearchResponse(
                listOf(
                    RecommendationOption("DEN-B-1", "Dentist B", "Checkup", "${request.appointmentDate} 12:00", "Privat"),
                ),
            )

            override fun book(optionId: String): BookingConfirmation = BookingConfirmation("BOOK-$optionId", "Booked")
        }

        @Bean
        @Primary
        fun testSessionRepository(): DentistSessionRepository = object : DentistSessionRepository {
            private val sessions = mutableMapOf<String, DentistSession>()

            override fun findByConversationId(conversationId: String): DentistSession? = sessions[conversationId]

            override fun save(conversationId: String, session: DentistSession): DentistSession {
                sessions[conversationId] = session
                return session
            }
        }

        @Bean
        @Primary
        fun testDentistAgentService(): DentistAgentService = DentistAgentService(
            properties = DentistAgentProperties(),
            dentistCatalogClients = listOf(testProviderAClient(), testProviderBClient()),
            sessionRepository = testSessionRepository(),
        )
    }
}
