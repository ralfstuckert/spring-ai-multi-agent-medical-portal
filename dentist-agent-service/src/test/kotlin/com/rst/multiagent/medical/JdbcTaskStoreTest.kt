package com.rst.multiagent.medical

import com.rst.multiagent.shared.A2aProtocol
import com.rst.multiagent.shared.AgentReply
import com.rst.multiagent.shared.WorkflowPhase
import com.rst.multiagent.shared.WorkflowState
import com.rst.multiagent.specialist.JdbcTaskStore
import com.rst.multiagent.specialist.ProviderCatalog
import com.rst.multiagent.specialist.ProviderCatalogClient
import org.a2aproject.sdk.spec.ListTasksParams
import org.a2aproject.sdk.spec.Message
import org.a2aproject.sdk.spec.Task
import org.a2aproject.sdk.spec.TaskState
import org.a2aproject.sdk.spec.TaskStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import java.time.OffsetDateTime

@SpringBootTest
class JdbcTaskStoreTest(
    @Autowired private val store: JdbcTaskStore,
) {

    @Test
    fun `saves, updates, lists and deletes tasks`() {
        assertNull(store.get("task-1"))

        store.save(task("task-1", "context-1", TaskState.TASK_STATE_INPUT_REQUIRED), false)
        store.save(task("task-2", "context-2", TaskState.TASK_STATE_INPUT_REQUIRED), false)
        val waiting = store.get("task-1")
        assertEquals("context-1", waiting?.contextId())
        assertEquals("Wo?", waiting?.let(A2aProtocol::readReply)?.assistantMessage)
        assertTrue(store.isTaskActive("task-1"))

        store.save(task("task-1", "context-1", TaskState.TASK_STATE_COMPLETED), false)
        assertEquals(TaskState.TASK_STATE_COMPLETED, store.get("task-1")?.status()?.state())
        assertFalse(store.isTaskActive("task-1"))
        assertTrue(store.isTaskFinalized("task-1"))

        val listed = store.list(ListTasksParams.builder().contextId("context-1").tenant("").build(), null)
        assertEquals(listOf("task-1"), listed.tasks().map { it.id() })

        store.delete("task-1")
        assertNull(store.get("task-1"))
    }

    private fun task(id: String, contextId: String, state: TaskState): Task {
        val reply = AgentReply("Wo?", WorkflowState(phase = WorkflowPhase.COLLECTING_REQUIREMENTS))
        val message = Message.builder()
            .role(Message.Role.ROLE_AGENT)
            .messageId("message-$id")
            .parts(A2aProtocol.replyParts(reply))
            .build()
        return Task.builder()
            .id(id)
            .contextId(contextId)
            .status(TaskStatus(state, message.takeIf { state == TaskState.TASK_STATE_INPUT_REQUIRED }, OffsetDateTime.now()))
            .artifacts(listOfNotNull(A2aProtocol.replyArtifact(reply).takeIf { state == TaskState.TASK_STATE_COMPLETED }))
            .build()
    }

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
