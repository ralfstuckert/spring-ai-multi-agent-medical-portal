package com.rst.multiagent.medical

import com.rst.multiagent.shared.A2aSdkSupport
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

@RestController
class DentistAgentController(
    private val service: DentistAgentService,
    private val properties: DentistAgentProperties,
) {

    @GetMapping("/.well-known/agent-card.json")
    fun agentCard(request: HttpServletRequest) = A2aSdkSupport.standardAgentCard(
        name = properties.agentName,
        description = "A2A dentist specialist for the medical services portal.",
        url = resolveBaseUrl(request),
        skills = listOf(
            A2aSdkSupport.standardSkill(
                "search_dentist_appointments",
                "Search dentist appointments",
                "Find and compare dentist appointments across connected providers.",
            ),
            A2aSdkSupport.standardSkill(
                "book_dentist_appointment",
                "Book dentist appointment",
                "Reserve the selected dentist appointment with the responsible provider.",
            ),
        ),
    )

    @GetMapping("/v1/card")
    fun restCard(request: HttpServletRequest) = agentCard(request)

    @PostMapping("/v1/message:send", consumes = [MediaType.APPLICATION_JSON_VALUE], produces = [MediaType.APPLICATION_JSON_VALUE])
    fun sendMessage(@RequestBody requestBody: String): ResponseEntity<String> {
        val request = A2aSdkSupport.parseRestSendMessageParams(requestBody)
        val envelope = A2aSdkSupport.toEnvelope(request.message())
        val result = service.handle(envelope)
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                A2aSdkSupport.toRestSendMessageResponseJson(
                    A2aSdkSupport.toTask(request.message(), result),
                ),
            )
    }

    private fun resolveBaseUrl(request: HttpServletRequest): String =
        properties.publicBaseUrl ?: "${request.scheme}://${request.serverName}:${request.serverPort}"
}
