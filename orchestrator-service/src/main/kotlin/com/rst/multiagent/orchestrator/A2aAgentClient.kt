package com.rst.multiagent.orchestrator

import com.rst.multiagent.shared.A2aProtocol
import com.rst.multiagent.shared.A2ui
import com.rst.multiagent.shared.A2aRestClient
import com.rst.multiagent.shared.AgentReply
import jakarta.annotation.PreDestroy
import org.a2aproject.sdk.spec.AgentCard
import org.a2aproject.sdk.spec.Task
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
    /** The A2UI messages of the reply, if A2UI was announced and the agent offers it. */
    val surface: List<Map<String, Any?>> = emptyList(),
)

interface A2aAgentClient {
    fun availableAgents(): List<AgentCard>

    /**
     * Starts a new task in the conversation, or continues the waiting task [taskId]; with
     * [ui] it announces a renderer of A2UI surfaces.
     */
    fun send(agentName: String, conversationId: String, message: String, taskId: String?, ui: Boolean = false): AgentTaskReply

    /** Sends a click on the A2UI surface [surfaceId] of the agent. */
    fun sendAction(agentName: String, conversationId: String, action: A2ui.Action, surfaceId: String, taskId: String?): AgentTaskReply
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

    override fun send(agentName: String, conversationId: String, message: String, taskId: String?, ui: Boolean): AgentTaskReply {
        val client = client(agentName)
        return taskReply(client.send(message, conversationId, taskId, ui = ui && A2aRestClient.supportsA2ui(client.agentCard)))
    }

    override fun sendAction(
        agentName: String,
        conversationId: String,
        action: A2ui.Action,
        surfaceId: String,
        taskId: String?,
    ): AgentTaskReply = taskReply(client(agentName).sendAction(action, surfaceId, conversationId, taskId))

    private fun client(agentName: String): A2aRestClient =
        clients[agentName]
            ?: availableAgents().let { clients[agentName] }
            ?: throw IllegalArgumentException("Unknown downstream agent: $agentName")

    private fun taskReply(task: Task) = AgentTaskReply(
        reply = A2aProtocol.readReply(task),
        waitingTaskId = task.id().takeIf { task.status().state() == TaskState.TASK_STATE_INPUT_REQUIRED },
        surface = A2aProtocol.readSurface(task),
    )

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
