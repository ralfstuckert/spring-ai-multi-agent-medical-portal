package com.rst.multiagent.shared

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.a2aproject.sdk.spec.AgentCapabilities
import org.a2aproject.sdk.spec.AgentCard
import org.a2aproject.sdk.spec.AgentExtension
import org.a2aproject.sdk.spec.AgentInterface
import org.a2aproject.sdk.spec.AgentSkill
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AgentCardJsonTest {

    private val objectMapper = jacksonObjectMapper()
    private val card = AgentCard.builder()
        .name("dentist-agent-service")
        .description("Dentist appointments")
        .version("0.1.0")
        .capabilities(
            AgentCapabilities.builder().streaming(false).pushNotifications(false)
                .extensions(listOf(AgentExtension("A2UI", A2ui.agentCapabilities, false, A2ui.EXTENSION_URI))).build(),
        )
        .defaultInputModes(listOf("text/plain"))
        .defaultOutputModes(listOf("text/plain"))
        .skills(listOf(AgentSkill.builder().id("search").name("Search").description("Finds").tags(listOf("medical")).examples(listOf("Zahnarzt in Berlin")).build()))
        .supportedInterfaces(listOf(AgentInterface("HTTP+JSON", "http://localhost:9081", null, "1.0")))
        .build()

    @Test
    fun `keeps what the orchestrator needs`() {
        // Through a generic map, as the registry keeps it
        val json = objectMapper.writeValueAsString(objectMapper.readValue(AgentCardJson.write(card), Map::class.java))
        val read = AgentCardJson.read(json)

        assertEquals(card.name(), read.name())
        assertEquals(card.description(), read.description())
        assertEquals(card.capabilities(), read.capabilities())
        assertTrue(A2aRestClient.supportsA2ui(read))
        assertEquals(card.supportedInterfaces(), read.supportedInterfaces())
        assertEquals(listOf("search", "Search", "Finds", listOf("medical"), listOf("Zahnarzt in Berlin")), read.skills().single().let { listOf(it.id(), it.name(), it.description(), it.tags(), it.examples()) })
        // The orchestrator keeps its client as long as the card stays equal
        assertEquals(read, AgentCardJson.read(json))
    }

    @Test
    fun `ignores fields of later versions`() {
        val json = AgentCardJson.write(card).replaceFirst("{", """{"futureField": 1,""")
        assertEquals("dentist-agent-service", AgentCardJson.read(json).name())
    }
}
