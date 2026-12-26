package com.rst.multiagent.orchestrator

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.rst.multiagent.shared.AgentCardJson
import org.a2aproject.sdk.spec.AgentCard
import org.a2aproject.sdk.spec.TransportProtocol
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

interface AgentRegistry {
    /** The agents that are registered now, each name once. */
    fun allAgents(): List<AgentCard>
}

/** Reads the agents from the AI Catalog of the registry (https://ai-catalog.io/specification/). */
@Component
class CatalogAgentRegistry(properties: OrchestratorProperties) : AgentRegistry {

    private val log = LoggerFactory.getLogger(javaClass)
    private val objectMapper = jacksonObjectMapper()
    private val http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(TIMEOUT).build()
    private val request = HttpRequest.newBuilder(URI("${properties.registryUrl.removeSuffix("/")}/.well-known/ai-catalog.json"))
        .timeout(TIMEOUT)
        .build()

    /** What the registry said last, for the time it does not answer. */
    @Volatile
    private var lastKnown: List<AgentCard> = emptyList()

    override fun allAgents(): List<AgentCard> =
        runCatching(::readCatalog)
            .onSuccess { lastKnown = it }
            .getOrElse { error ->
                log.warn("The registry does not answer, going on with the {} agents known last: {}", lastKnown.size, error.toString())
                lastKnown
            }

    private fun readCatalog(): List<AgentCard> {
        val response = http.send(request, HttpResponse.BodyHandlers.ofString())
        check(response.statusCode() == 200) { "Status ${response.statusCode()} from ${request.uri()}" }
        val entries = objectMapper.readTree(response.body())["entries"]
        check(entries != null && entries.isArray) { "No AI Catalog at ${request.uri()}" }
        return entries
            .filter { it["type"]?.asText() == AGENT_CARD_TYPE }
            .mapNotNull(::readCard)
            .distinctBy { it.name() }
    }

    /** Null for a card that cannot be used, so that it does not keep the other agents away. */
    private fun readCard(entry: JsonNode): AgentCard? =
        runCatching {
            AgentCardJson.read(entry["data"].toString()).also { card ->
                check(card.supportedInterfaces().any { it.protocolBinding() == TransportProtocol.HTTP_JSON.asString() }) {
                    "no interface for ${TransportProtocol.HTTP_JSON.asString()}"
                }
            }
        }.onFailure { log.warn("Skipping the catalog entry {}: {}", entry["identifier"], it.toString()) }.getOrNull()

    private companion object {
        const val AGENT_CARD_TYPE = "application/a2a-agent-card+json"
        val TIMEOUT: Duration = Duration.ofSeconds(2)
    }
}
