package com.rst.multiagent.orchestrator

import com.rst.multiagent.shared.ConversationMessage
import com.rst.multiagent.shared.ConversationSnapshot
import com.rst.multiagent.shared.MessageRole
import com.rst.multiagent.shared.testing.ClaudeStub
import com.rst.multiagent.shared.testing.ServiceModel
import org.a2aproject.sdk.spec.AgentCapabilities
import org.a2aproject.sdk.spec.AgentCard
import org.a2aproject.sdk.spec.AgentInterface
import org.a2aproject.sdk.spec.AgentSkill
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.ai.chat.messages.AssistantMessage
import org.springframework.ai.chat.model.ChatModel
import org.springframework.ai.chat.model.ChatResponse
import org.springframework.ai.chat.model.Generation
import org.springframework.ai.chat.prompt.Prompt

/** Routes with fixed answers of the model; the smoke test checks the real one. */
class LlmConversationAgentRouterTest {

    private var prompt = ""

    private fun decide(answer: String, message: String = "Hallo"): AgentRoutingDecision {
        val model = object : ChatModel {
            override fun call(request: Prompt): ChatResponse {
                prompt = request.contents
                return ChatResponse(listOf(Generation(AssistantMessage(answer))))
            }
        }
        return decide(model, message)
    }

    private fun decide(model: ChatModel, message: String = "Hallo"): AgentRoutingDecision {
        val snapshot = ConversationSnapshot("c", messages = listOf(ConversationMessage(MessageRole.USER, message)))
        return LlmConversationAgentRouter(model).decide(snapshot, listOf(card("dentist", "Dental care"), card("ophthalmologist", "Eye care")))
    }

    private fun card(name: String, description: String): AgentCard = AgentCard.builder()
        .name(name).description(description).version("1").capabilities(AgentCapabilities.builder().build())
        .defaultInputModes(listOf("text/plain")).defaultOutputModes(listOf("text/plain"))
        .skills(listOf(AgentSkill.builder().id("search").name("Search").description("Finds $description").tags(listOf("x")).build()))
        .supportedInterfaces(listOf(AgentInterface("HTTP+JSON", "http://$name.test/", null, "1.0")))
        .build()

    @Test
    fun `delegates to an agent of the cards`() {
        val decision = decide("""{"action":"DELEGATE","targetAgentName":"ophthalmologist"}""", "Meine Augen tränen")
        assertEquals(AgentRoutingDecision(RoutingAction.DELEGATE, "ophthalmologist"), decision)
        listOf("dentist", "Finds Eye care", "Meine Augen tränen").forEach { assertTrue(it in prompt, it) }
    }

    @Test
    fun `passes a question of the model on`() {
        val decision = decide("""{"action":"ASK_CLARIFICATION","assistantMessage":"Zahnarzt oder Augenarzt?"}""")
        assertEquals(AgentRoutingDecision(RoutingAction.ASK_CLARIFICATION, assistantMessage = "Zahnarzt oder Augenarzt?"), decision)
    }

    @Test
    fun `accepts no unknown agent`() {
        assertThrows<IllegalStateException> { decide("""{"action":"DELEGATE","targetAgentName":"cardiologist"}""") }
    }

    @Test
    fun `reads an answer of Claude that starts with thinking`() =
        ClaudeStub.thinking("""{"action":"DELEGATE","targetAgentName":"dentist"}""").use { claude ->
            val decision = ServiceModel.useClaude(claude) { decide(it) }
            assertEquals(AgentRoutingDecision(RoutingAction.DELEGATE, "dentist"), decision)
            val request = claude.requests.single()
            assertTrue("claude-haiku-5-5" in request, request)
            // The Claude API rejects these
            listOf("temperature", "top_p", "top_k").forEach { assertFalse("\"$it\"" in request, request) }
        }

    @Test
    fun `fails like with an unreadable answer if Claude refuses`() = ClaudeStub.refusing().use { claude ->
        assertThrows<RuntimeException> { ServiceModel.useClaude(claude) { decide(it) } }
        assertThrows<RuntimeException> { decide("keine Ahnung") }
        assertEquals(1, claude.requests.size)
    }
}
