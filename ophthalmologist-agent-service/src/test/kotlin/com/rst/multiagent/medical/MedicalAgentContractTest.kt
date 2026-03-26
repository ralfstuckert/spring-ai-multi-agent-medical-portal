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
class OphthalmologistAgentContractTest(
    @LocalServerPort private val port: Int,
) {

    @Test
    fun `exposes agent card and standard send endpoint`() {
        val client = RestClient.create("http://localhost:$port")

        val card = client.get()
            .uri("/v1/card")
            .retrieve()
            .body(Map::class.java)
        assertEquals("ophthalmologist-agent-service", card?.get("name"))

        val response = client.post()
            .uri("/v1/message:send")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                A2aSdkSupport.toRestSendMessageRequestJson(
                    A2AEnvelope(
                        conversationId = "contract-ophthalmologist",
                        latestUserMessage = "Morgen Augenarzt in Berlin",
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
        fun testProviderAClient(): OphthalmologistCatalogClient = object : OphthalmologistCatalogClient {
            override val providerId: String = "ophthalmologist-provider-a"
            override val providerName: String = "Augenzentrum Nord"

            override fun search(request: AppointmentSearchRequest): SearchResponse = SearchResponse(
                listOf(
                    RecommendationOption("OPH-A-1", "Ophthalmologist A", "Checkup", "${request.appointmentDate} 09:15", "Kasse"),
                    RecommendationOption("OPH-A-2", "Ophthalmologist A", "Checkup", "${request.appointmentDate} 11:30", "Kasse"),
                ),
            )

            override fun book(optionId: String): BookingConfirmation = BookingConfirmation("BOOK-$optionId", "Booked")
        }

        @Bean
        fun testProviderBClient(): OphthalmologistCatalogClient = object : OphthalmologistCatalogClient {
            override val providerId: String = "ophthalmologist-provider-b"
            override val providerName: String = "Augenzentrum Süd"

            override fun search(request: AppointmentSearchRequest): SearchResponse = SearchResponse(
                listOf(
                    RecommendationOption("OPH-B-1", "Ophthalmologist B", "Checkup", "${request.appointmentDate} 12:45", "Privat"),
                ),
            )

            override fun book(optionId: String): BookingConfirmation = BookingConfirmation("BOOK-$optionId", "Booked")
        }

        @Bean
        @Primary
        fun testSessionRepository(): OphthalmologistSessionRepository = object : OphthalmologistSessionRepository {
            private val sessions = mutableMapOf<String, OphthalmologistSession>()

            override fun findByConversationId(conversationId: String): OphthalmologistSession? = sessions[conversationId]

            override fun save(conversationId: String, session: OphthalmologistSession): OphthalmologistSession {
                sessions[conversationId] = session
                return session
            }
        }

        @Bean
        @Primary
        fun testOphthalmologistAgentService(): OphthalmologistAgentService = OphthalmologistAgentService(
            properties = OphthalmologistAgentProperties(),
            ophthalmologistCatalogClients = listOf(testProviderAClient(), testProviderBClient()),
            sessionRepository = testSessionRepository(),
        )
    }
}
