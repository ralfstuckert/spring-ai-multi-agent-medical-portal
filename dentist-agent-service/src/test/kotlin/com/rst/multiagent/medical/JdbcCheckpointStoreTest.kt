package com.rst.multiagent.medical

import com.rst.multiagent.specialist.JdbcCheckpointStore
import com.rst.multiagent.specialist.ProviderCatalog
import com.rst.multiagent.specialist.ProviderCatalogClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.springframework.ai.agent.ResumeState
import org.springframework.ai.agent.RunIdentification
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.mockito.Mockito.mock
import tools.jackson.databind.node.JsonNodeFactory

@SpringBootTest
class JdbcCheckpointStoreTest(
    @Autowired private val store: JdbcCheckpointStore,
) {

    @Test
    fun `saves, overwrites and deletes the snapshot of a run`() {
        val runId = RunIdentification("conversation-1", "conversation-1")
        assertNull(store.getLatestSnapshot(runId))

        store.save(runId, snapshot("erfassen", 1))
        assertEquals("erfassen", store.getLatestSnapshot(runId)?.name)

        store.save(runId, snapshot("warten", 2))
        val latest = store.getLatestSnapshot(runId)
        assertEquals("warten", latest?.name)
        assertEquals(2, latest?.serializedStorage?.get("step")?.asInt())

        store.delete(runId)
        assertNull(store.getLatestSnapshot(runId))
    }

    private fun snapshot(node: String, step: Int): ResumeState =
        ResumeState.forLeaf(node, emptyList(), mapOf("step" to JsonNodeFactory.instance.numberNode(step)), null)

    @TestConfiguration
    class TestConfig {

        /** The agent needs a provider to start, but this test does not call it. */
        @Bean
        @Primary
        fun testProviderCatalog(): ProviderCatalog = object : ProviderCatalog {
            override val clients = listOf(mock(ProviderCatalogClient::class.java))
        }
    }
}
