package com.rst.multiagent.orchestrator

import com.rst.multiagent.shared.A2AEnvelope
import com.rst.multiagent.shared.A2aSdkSupport
import com.rst.multiagent.shared.AgentReply
import io.a2a.client.http.A2ACardResolver
import io.a2a.client.http.JdkA2AHttpClient
import io.a2a.client.transport.rest.RestTransport
import io.a2a.client.transport.spi.interceptors.ClientCallContext
import io.a2a.spec.AgentCard
import io.a2a.spec.MessageSendParams
import jakarta.annotation.PreDestroy
import org.springframework.stereotype.Component
import java.util.concurrent.ConcurrentHashMap

interface A2aAgentClient {
    fun availableAgents(): List<AgentCard>
    fun send(agentName: String, envelope: A2AEnvelope): AgentReply
}

@Component
class HttpA2aAgentClient(
    private val properties: OrchestratorProperties,
) : A2aAgentClient {

    private val httpClient = JdkA2AHttpClient()
    private val clientCallContext = ClientCallContext(emptyMap(), emptyMap())
    private val cardCache = ConcurrentHashMap<String, AgentCard>()
    private val transportCache = ConcurrentHashMap<String, RestTransport>()

    override fun availableAgents(): List<AgentCard> =
        properties.agentBaseUrls
            .mapNotNull(::discoverCard)
            .sortedBy { it.name() }

    override fun send(agentName: String, envelope: A2AEnvelope): AgentReply {
        val card = cardCache[agentName]
            ?: availableAgents().firstOrNull { it.name() == agentName }
            ?: throw IllegalArgumentException("Unknown downstream agent: $agentName")
        val transport = transportCache.computeIfAbsent(agentName) { RestTransport(card) }
        val event = transport.sendMessage(
            MessageSendParams(A2aSdkSupport.toSdkMessage(envelope), null, emptyMap()),
            clientCallContext,
        )
        return A2aSdkSupport.toAgentReply(event)
    }

    private fun discoverCard(baseUrl: String): AgentCard? {
        val card = runCatching {
            A2ACardResolver(httpClient, baseUrl.removeSuffix("/")).agentCard
        }.getOrNull() ?: return null

        cardCache[card.name()] = card
        return card
    }

    @PreDestroy
    fun close() {
        transportCache.values.forEach(RestTransport::close)
    }
}
