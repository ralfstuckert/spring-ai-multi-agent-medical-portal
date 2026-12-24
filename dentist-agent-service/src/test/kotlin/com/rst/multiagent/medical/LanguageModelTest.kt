package com.rst.multiagent.medical

import com.rst.multiagent.shared.testing.ClaudeStub
import com.rst.multiagent.shared.testing.ServiceModel
import com.rst.multiagent.specialist.LlmSearchRequestReader
import com.rst.multiagent.specialist.SearchDetails
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

/** The choice of the provider with the configuration of the service, and answers of Claude over HTTP. */
class LanguageModelTest {

    private val today = LocalDate.of(2026, 12, 23)

    @Test
    fun `uses only OpenAI without a choice`() {
        assertEquals(listOf("OpenAiChatModel" to "gpt-5-mini"), ServiceModel.chatModels(mapOf("OPENAI_API_KEY" to "test")))
    }

    @Test
    fun `uses only Claude if chosen, without a key for OpenAI`() {
        assertEquals(
            listOf("AnthropicChatModel" to "claude-haiku-5-5"),
            ServiceModel.chatModels(mapOf("MEDICAL_LLM" to "anthropic", "ANTHROPIC_API_KEY" to "test")),
        )
    }

    @Test
    fun `takes another model of Claude from the environment`() {
        val environment = mapOf("MEDICAL_LLM" to "anthropic", "ANTHROPIC_API_KEY" to "test", "SPRING_AI_ANTHROPIC_CHAT_MODEL" to "another-model")
        assertEquals(listOf("AnthropicChatModel" to "another-model"), ServiceModel.chatModels(environment))
    }

    @Test
    fun `reads an answer of Claude that starts with thinking`() =
        ClaudeStub.thinking("""{"city":"Berlin","date":"2026-12-24"}""").use { claude ->
            val details = ServiceModel.useClaude(claude) { LlmSearchRequestReader(it).read("Morgen Zahnarzt in Berlin", SearchDetails(), today) }

            assertEquals(SearchDetails("Berlin", LocalDate.of(2026, 12, 24)), details)
            val request = claude.requests.single()
            assertTrue("claude-haiku-5-5" in request, request)
            // The Claude API rejects these
            listOf("temperature", "top_p", "top_k").forEach { assertFalse("\"$it\"" in request, request) }
        }

    /** The dialog then asks to send the message again and keeps the city, see SpecialistAgentServiceTest. */
    @Test
    fun `reports a message as not read if Claude refuses`() = ClaudeStub.refusing().use { claude ->
        assertNull(ServiceModel.useClaude(claude) { LlmSearchRequestReader(it).read("morgen", SearchDetails("Berlin"), today) })
        assertEquals(1, claude.requests.size)
    }
}
