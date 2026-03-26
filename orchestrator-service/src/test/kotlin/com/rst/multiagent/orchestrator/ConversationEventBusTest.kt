package com.rst.multiagent.orchestrator

import com.rst.multiagent.shared.ConversationSnapshot
import com.rst.multiagent.shared.WorkflowPhase
import com.rst.multiagent.shared.WorkflowState
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import java.util.concurrent.CopyOnWriteArrayList

class ConversationEventBusTest {

    @Test
    fun `publish tolerates stale emitters`() {
        val eventBus = ConversationEventBus()
        val conversationId = "conversation-1"
        val staleEmitter = object : SseEmitter(0L) {
            override fun send(builder: SseEventBuilder) {
                throw IllegalStateException("Emitter already closed")
            }
        }

        val emitters = eventBus.emitters()
        emitters[conversationId] = CopyOnWriteArrayList(listOf(staleEmitter))

        val snapshot = ConversationSnapshot(
            conversationId = conversationId,
            workflowState = WorkflowState(phase = WorkflowPhase.ROUTING),
        )

        assertDoesNotThrow { eventBus.publish(snapshot) }
        assertTrue(emitters[conversationId].isNullOrEmpty())
    }

    @Suppress("UNCHECKED_CAST")
    private fun ConversationEventBus.emitters(): MutableMap<String, CopyOnWriteArrayList<SseEmitter>> {
        val field = ConversationEventBus::class.java.getDeclaredField("emitters")
        field.isAccessible = true
        return field.get(this) as MutableMap<String, CopyOnWriteArrayList<SseEmitter>>
    }
}
