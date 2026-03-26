package com.rst.multiagent.orchestrator

import com.rst.multiagent.shared.ConversationSnapshot
import org.springframework.stereotype.Component
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

@Component
class ConversationEventBus {

    private val emitters = ConcurrentHashMap<String, CopyOnWriteArrayList<SseEmitter>>()

    fun subscribe(conversationId: String, snapshot: ConversationSnapshot): SseEmitter {
        val emitter = SseEmitter(0L)
        emitters.computeIfAbsent(conversationId) { CopyOnWriteArrayList() }.add(emitter)

        emitter.onCompletion { remove(conversationId, emitter) }
        emitter.onTimeout { remove(conversationId, emitter) }
        emitter.onError { remove(conversationId, emitter) }

        if (!send(emitter, snapshot)) {
            remove(conversationId, emitter)
        }
        return emitter
    }

    fun publish(snapshot: ConversationSnapshot) {
        emitters[snapshot.conversationId]?.removeIf { emitter -> !send(emitter, snapshot) }
    }

    private fun send(emitter: SseEmitter, snapshot: ConversationSnapshot): Boolean {
        try {
            emitter.send(
                SseEmitter.event()
                    .name("conversation")
                    .data(snapshot),
            )
            return true
        } catch (_: IOException) {
            emitter.complete()
            return false
        } catch (_: Exception) {
            emitter.complete()
            return false
        }
    }

    private fun remove(conversationId: String, emitter: SseEmitter) {
        emitters[conversationId]?.remove(emitter)
    }
}
