package com.rst.multiagent.shared

import org.a2aproject.sdk.client.http.A2ACardResolver
import org.a2aproject.sdk.client.http.JdkA2AHttpClient
import org.a2aproject.sdk.client.transport.rest.RestTransport
import org.a2aproject.sdk.client.transport.spi.interceptors.ClientCallContext
import org.a2aproject.sdk.spec.AgentCard
import org.a2aproject.sdk.spec.MessageSendParams
import org.a2aproject.sdk.spec.Task
import org.a2aproject.sdk.spec.TransportProtocol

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
    fun send(text: String, contextId: String, taskId: String? = null): Task {
        val params = MessageSendParams.builder().message(A2aProtocol.userMessage(text, contextId, taskId)).build()
        return when (val result = transport.sendMessage(params, CALL_CONTEXT)) {
            is Task -> result
            else -> throw IllegalStateException("Agent ${agentCard.name()} answered without a task: $result")
        }
    }

    override fun close() = transport.close()

    companion object {
        // The JDK client, so that no provider has to be found on the class path of an executable JAR
        private val HTTP_CLIENT = JdkA2AHttpClient()
        private val CALL_CONTEXT = ClientCallContext(emptyMap(), emptyMap())

        /** The agent card served at `<baseUrl>/.well-known/agent-card.json`. */
        fun discover(baseUrl: String): AgentCard =
            A2ACardResolver.builder().httpClient(HTTP_CLIENT).baseUrl(baseUrl.removeSuffix("/")).build().agentCard
    }
}
