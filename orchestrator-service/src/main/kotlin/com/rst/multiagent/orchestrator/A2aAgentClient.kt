package com.rst.multiagent.orchestrator

import com.rst.multiagent.shared.A2aProtocol
import com.rst.multiagent.shared.A2aRestClient
import com.rst.multiagent.shared.AgentReply
import jakarta.annotation.PreDestroy
import org.a2aproject.sdk.spec.AgentCard
import org.a2aproject.sdk.spec.TaskState
import org.springframework.stereotype.Component
import java.util.concurrent.ConcurrentHashMap

/**
 * The reply of an agent and the ID of its task while the task waits for the next
 * message; `null` once the task is done.
 */
data class AgentTaskReply(
    val reply: AgentReply,
    val waitingTaskId: String?,
)

interface A2aAgentClient {
    fun availableAgents(): List<AgentCard>

    /** Starts a new task in the conversation, or continues the waiting task [taskId]. */
    fun send(agentName: String, conversationId: String, message: String, taskId: String?): AgentTaskReply
}

@Component
class HttpA2aAgentClient(
    private val properties: OrchestratorProperties,
) : A2aAgentClient {

    private val clients = ConcurrentHashMap<String, A2aRestClient>()

    override fun availableAgents(): List<AgentCard> =
        properties.agentBaseUrls
            .mapNotNull(::discoverCard)
            .sortedBy { it.name() }

    override fun send(agentName: String, conversationId: String, message: String, taskId: String?): AgentTaskReply {
        val client = clients[agentName]
            ?: availableAgents().let { clients[agentName] }
            ?: throw IllegalArgumentException("Unknown downstream agent: $agentName")
        val task = client.send(message, conversationId, taskId)
        return AgentTaskReply(
            reply = A2aProtocol.readReply(task),
            waitingTaskId = task.id().takeIf { task.status().state() == TaskState.TASK_STATE_INPUT_REQUIRED },
        )
    }

    private fun discoverCard(baseUrl: String): AgentCard? {
        val card = runCatching { A2aRestClient.discover(baseUrl) }.getOrNull() ?: return null
        // A changed card, after an agent restarted elsewhere, replaces the client
        clients.compute(card.name()) { _, current ->
            if (current?.agentCard == card) {
                current
            } else {
                current?.close()
                A2aRestClient(card)
            }
        }
        return card
    }

    @PreDestroy
    fun close() {
        clients.values.forEach(A2aRestClient::close)
    }
}
