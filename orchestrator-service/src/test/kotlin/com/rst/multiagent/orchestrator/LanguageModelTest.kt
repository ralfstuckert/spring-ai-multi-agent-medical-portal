package com.rst.multiagent.orchestrator

import com.rst.multiagent.shared.testing.ServiceModel
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The choice of the provider with the configuration of the service. */
class LanguageModelTest {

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
}
