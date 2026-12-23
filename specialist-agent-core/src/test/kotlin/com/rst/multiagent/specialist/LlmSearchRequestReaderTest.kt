package com.rst.multiagent.specialist

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.ai.chat.messages.AssistantMessage
import org.springframework.ai.chat.model.ChatModel
import org.springframework.ai.chat.model.ChatResponse
import org.springframework.ai.chat.model.Generation
import org.springframework.ai.chat.prompt.Prompt
import java.time.Duration
import java.time.LocalDate

class LlmSearchRequestReaderTest {

    private val today = LocalDate.of(2026, 12, 23)
    private var prompt = ""

    private fun read(
        message: String = "Zahnarzt",
        known: SearchDetails = SearchDetails(),
        timeout: Duration = Duration.ofSeconds(5),
        answer: () -> String,
    ): SearchDetails? {
        val model = object : ChatModel {
            override fun call(request: Prompt): ChatResponse {
                prompt = request.contents
                return ChatResponse(listOf(Generation(AssistantMessage(answer()))))
            }
        }
        return LlmSearchRequestReader(model, timeout).read(message, known, today)
    }

    @Test
    fun `reads city and date`() {
        assertEquals(
            SearchDetails("Berlin", LocalDate.of(2026, 12, 24)),
            read { """{"city": " Berlin ", "date": "2026-12-24"}""" },
        )
    }

    @ParameterizedTest
    @ValueSource(strings = ["""{"city": null, "date": null}""", """{"city": "", "date": "null"}""", "{}"])
    fun `takes a missing value as not named`(answer: String) {
        assertEquals(SearchDetails(), read { answer })
    }

    @Test
    fun `reads a single value`() {
        assertEquals(SearchDetails(city = "Berlin"), read { """{"city": "Berlin", "date": null}""" })
    }

    @ParameterizedTest
    @ValueSource(strings = ["""{"city": "Berlin", "date": "morgen"}""", """{"city": "Berlin", "date": "2026-02-30"}""", "Gerne!", ""])
    fun `reports an answer it cannot read`(answer: String) {
        assertNull(read { answer })
    }

    @Test
    fun `reports a failed call`() {
        assertNull(read { throw IllegalStateException("401") })
    }

    @Test
    fun `gives up after the timeout`() {
        val start = System.nanoTime()
        assertNull(read(timeout = Duration.ofMillis(100)) { Thread.sleep(5_000); "{}" })
        assertTrue(Duration.ofNanos(System.nanoTime() - start) < Duration.ofSeconds(3))
    }

    @Test
    fun `tells the model today, the next days, the known values and the message as written`() {
        read("Am {Freitag}?", SearchDetails(city = "Hamburg")) { "{}" }

        assertTrue("Today: Mittwoch 2026-12-23" in prompt, prompt)
        assertTrue("Freitag 2026-12-25" in prompt)
        assertTrue("Known city: Hamburg" in prompt)
        assertTrue("Known date: none" in prompt)
        assertTrue(prompt.trimEnd().endsWith("Am {Freitag}?"))
    }
}
