package com.rst.multiagent.orchestrator

import com.rst.multiagent.shared.ConversationChannel
import com.rst.multiagent.shared.ConversationSnapshot
import com.rst.multiagent.shared.ConversationStepResult
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import org.springframework.http.MediaType
import org.springframework.validation.annotation.Validated
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter

data class UserMessageRequest(
    @field:NotBlank
    val userMessage: String,
)

@Validated
@RestController
@RequestMapping("/api/conversations")
class ConversationController(
    private val service: ConversationOrchestratorService,
) {

    @PostMapping
    fun createConversation(): ConversationSnapshot = service.createConversation()

    @PostMapping("/{conversationId}/messages")
    fun addMessage(
        @PathVariable conversationId: String,
        @Valid @RequestBody request: UserMessageRequest,
    ): ConversationStepResult = service.step(conversationId, request.userMessage, ConversationChannel.REST)

    @GetMapping("/{conversationId}/events", produces = [MediaType.TEXT_EVENT_STREAM_VALUE])
    fun streamConversation(@PathVariable conversationId: String): SseEmitter = service.subscribe(conversationId)
}
