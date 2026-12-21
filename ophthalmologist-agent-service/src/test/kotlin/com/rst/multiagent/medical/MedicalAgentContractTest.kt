package com.rst.multiagent.medical

import com.rst.multiagent.shared.A2AEnvelope
import com.rst.multiagent.shared.A2aSdkSupport
import com.rst.multiagent.shared.AppointmentSearchRequest
import com.rst.multiagent.shared.BookingConfirmation
import com.rst.multiagent.shared.RecommendationOption
import com.rst.multiagent.shared.SearchResponse
import com.rst.multiagent.specialist.ProviderCatalog
import com.rst.multiagent.specialist.ProviderCatalogClient
import org.junit.jupiter.api.Assertions.assertEquals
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
    private val client = RestClient.create("http://localhost:$port")

    @Test
    fun `exposes agent card and standard send endpoint`() {
        val card = client.get()
            .uri("/v1/card")
            .retrieve()
            .body(Map::class.java)
        assertEquals("ophthalmologist-agent-service", card?.get("name"))

        val searchReply = send("Morgen Augenarzt in Berlin")
        assertTrue(searchReply.contains("\"task\""))
        assertTrue(searchReply.contains("OPH-A-1"))

        // The session is read back from the database
        assertTrue(send("1").contains("AWAITING_CONFIRMATION"))
    }

    private fun send(text: String): String =
        client.post()
            .uri("/v1/message:send")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                A2aSdkSupport.toRestSendMessageRequestJson(
                    A2AEnvelope(conversationId = "contract-ophthalmologist", latestUserMessage = text),
                ),
            )
            .retrieve()
            .body(String::class.java)
            .orEmpty()

    @TestConfiguration
    class TestConfig {

        @Bean
        @Primary
        fun testProviderCatalog(): ProviderCatalog = object : ProviderCatalog {
            override val clients = listOf(
                TestProviderClient("ophthalmologist-provider-a", "Augenzentrum Nord", "OPH-A-1", "11:00"),
                TestProviderClient("ophthalmologist-provider-b", "Augenzentrum Süd", "OPH-B-1", "12:00"),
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
