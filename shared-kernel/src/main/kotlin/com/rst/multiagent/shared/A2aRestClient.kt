package com.rst.multiagent.shared

import org.a2aproject.sdk.client.http.A2ACardResolver
import org.a2aproject.sdk.client.http.JdkA2AHttpClient
import org.a2aproject.sdk.client.transport.rest.RestTransport
import org.a2aproject.sdk.client.transport.spi.interceptors.ClientCallContext
import org.a2aproject.sdk.common.A2AHeaders
import org.a2aproject.sdk.spec.AgentCard
import org.a2aproject.sdk.spec.Message
import org.a2aproject.sdk.spec.MessageSendParams
import org.a2aproject.sdk.spec.Task
import org.a2aproject.sdk.spec.TaskQueryParams
import org.a2aproject.sdk.spec.TaskState
import org.a2aproject.sdk.spec.TransportProtocol
import java.time.Duration

/**
 * Talks A2A 1.0 over HTTP+JSON to one agent, with the synchronous REST transport of the
 * SDK: each call waits until the task waits for input or is done.
 */
class A2aRestClient(val agentCard: AgentCard) : AutoCloseable {

    private val transport = RestTransport(
        HTTP_CLIENT,
        agentCard,
        agentCard.supportedInterfaces().first { it.protocolBinding() == TransportProtocol.HTTP_JSON.asString() },
        null,
    )

    /**
     * Sends the patient message to the agent: without a task ID it starts a new task in
     * the given context, with one it continues the waiting task.
     */
    fun send(text: String, contextId: String, taskId: String? = null, ui: Boolean = false): Task =
        send(A2aProtocol.userMessage(text, contextId, taskId, ui), ui)

    /** Sends a click of the patient on the A2UI surface of the waiting task. */
    fun sendAction(action: A2ui.Action, surfaceId: String, contextId: String, taskId: String?): Task =
        send(A2aProtocol.actionMessage(action, surfaceId, contextId, taskId), ui = true)

    private fun send(message: Message, ui: Boolean): Task {
        val params = MessageSendParams.builder().message(message).build()
        val callContext = if (ui) A2UI_CALL_CONTEXT else CALL_CONTEXT
        return when (val result = transport.sendMessage(params, callContext)) {
            is Task -> awaitReply(result, callContext)
            else -> throw IllegalStateException("Agent ${agentCard.name()} answered without a task: $result")
        }
    }

    /**
     * A2A 1.0 lets an agent answer a blocking send with a task that is still at work; the
     * reply then follows in the task, so it is read again until it waits or ends.
     */
    private fun awaitReply(task: Task, callContext: ClientCallContext): Task {
        var current = task
        val deadline = System.nanoTime() + REPLY_TIMEOUT.toNanos()
        while (current.status().state() in PENDING_STATES && System.nanoTime() < deadline) {
            Thread.sleep(REPLY_POLL_INTERVAL)
            current = transport.getTask(TaskQueryParams(current.id()), callContext)
        }
        return current
    }

    override fun close() = transport.close()

    companion object {
        // The JDK client, so that no provider has to be found on the class path of an executable JAR
        private val HTTP_CLIENT = JdkA2AHttpClient()
        private val CALL_CONTEXT = ClientCallContext(emptyMap(), emptyMap())

        private val PENDING_STATES = setOf(TaskState.TASK_STATE_SUBMITTED, TaskState.TASK_STATE_WORKING)
        private val REPLY_TIMEOUT = Duration.ofSeconds(60)
        private val REPLY_POLL_INTERVAL = Duration.ofMillis(200)

        // Requests the A2UI extension, as A2A 1.0 asks of a client that uses one
        private val A2UI_CALL_CONTEXT = ClientCallContext(emptyMap(), mapOf(A2AHeaders.A2A_EXTENSIONS to A2ui.EXTENSION_URI))

        /** Whether the agent offers A2UI surfaces in the basic catalog. */
        fun supportsA2ui(card: AgentCard): Boolean =
            card.capabilities()?.extensions()?.any { it.uri() == A2ui.EXTENSION_URI } == true

        /** The agent card served at `<baseUrl>/.well-known/agent-card.json`. */
        fun discover(baseUrl: String): AgentCard =
            A2ACardResolver.builder().httpClient(HTTP_CLIENT).baseUrl(baseUrl.removeSuffix("/")).build().agentCard
    }
}
