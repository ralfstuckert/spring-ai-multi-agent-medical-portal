package com.rst.multiagent.specialist

import com.rst.multiagent.shared.A2aSdkSupport
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RestController

@RestController
class SpecialistAgentController(
    private val service: SpecialistAgentService,
    private val properties: SpecialistAgentProperties,
) {

    @GetMapping("/.well-known/agent-card.json")
    fun agentCard(request: HttpServletRequest) = A2aSdkSupport.standardAgentCard(
        name = properties.agentName,
        description = "A2A ${properties.specialty} specialist for the medical services portal.",
        url = resolveBaseUrl(request),
        skills = listOf(
            A2aSdkSupport.standardSkill(
                "search_${properties.specialty}_appointments",
                "Search ${properties.specialty} appointments",
                "Find and compare ${properties.specialty} appointments across connected providers.",
            ),
            A2aSdkSupport.standardSkill(
                "book_${properties.specialty}_appointment",
                "Book ${properties.specialty} appointment",
                "Reserve the selected ${properties.specialty} appointment with the responsible provider.",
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
