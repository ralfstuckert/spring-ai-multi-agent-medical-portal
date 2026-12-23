package com.rst.multiagent.shared

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RecommendationOptionTest {

    @Test
    fun `reads an option of a provider that names no practice, address or duration`() {
        val option: RecommendationOption = jacksonObjectMapper().readValue(
            """{"id":"X-1","title":"Praxis","description":"Checkup","start":"2026-03-23 09:00","priceLabel":"Kasse"}""",
        )

        assertEquals("", option.practiceId)
        assertEquals("", option.address)
        assertEquals(null, option.durationMinutes)
    }
}
