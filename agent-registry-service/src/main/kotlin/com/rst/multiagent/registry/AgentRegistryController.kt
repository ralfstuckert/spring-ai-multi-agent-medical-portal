package com.rst.multiagent.registry

import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.time.Duration
import java.time.Instant

data class RegistrationRequest(val id: String?, val ttlSeconds: Long?, val agentCard: Map<String, Any?>?)

data class RegistrationResponse(val status: String, val leaseToken: String, val expiresAt: Instant)

data class HeartbeatResponse(val expiresAt: Instant)

/** An AI Catalog 0.9, see https://ai-catalog.io/specification/. */
data class AiCatalog(val specVersion: String, val entries: List<Entry>) {
    data class Entry(val identifier: String, val type: String, val data: Map<String, Any?>)
}

/**
 * Registering follows a part of the API of a2a-registry-server
 * (https://github.com/a2a-lib/a2a-registry-server), as there is no standard for it; finding
 * follows AI Catalog.
 */
@RestController
class AgentRegistryController(private val registrations: AgentRegistrations) {

    @PostMapping("/v1/agents")
    @ResponseStatus(HttpStatus.CREATED)
    fun register(@RequestBody request: RegistrationRequest): RegistrationResponse {
        val id = request.id?.takeIf(ID::matches) ?: reject("id must consist of letters, digits, '.', '_' and '-'.")
        val ttlSeconds = request.ttlSeconds?.takeIf { it in TTL_SECONDS }
            ?: reject("ttlSeconds must be between ${TTL_SECONDS.first} and ${TTL_SECONDS.last}.")
        val agentCard = request.agentCard ?: reject("agentCard is missing.")
        if (!agentCard["name"].isText()) reject("agentCard.name is missing.")
        val interfaces = agentCard["supportedInterfaces"] as? List<*>
        if (interfaces.isNullOrEmpty() || !interfaces.all { (it as? Map<*, *>)?.get("url").isText() }) {
            reject("agentCard.supportedInterfaces must name at least one interface, each with its url.")
        }
        return registrations.register(id, agentCard, Duration.ofSeconds(ttlSeconds))
            .let { RegistrationResponse("registered", it.leaseToken, it.expiresAt) }
    }

    @PostMapping("/v1/agents/{id}/heartbeat")
    fun heartbeat(@PathVariable id: String, @RequestHeader(LEASE_TOKEN, required = false) leaseToken: String?) =
        HeartbeatResponse(registrations.renew(id, leaseToken).expiresAt)

    @DeleteMapping("/v1/agents/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun unregister(@PathVariable id: String, @RequestHeader(LEASE_TOKEN, required = false) leaseToken: String?) =
        registrations.remove(id, leaseToken)

    @GetMapping("/.well-known/ai-catalog.json")
    fun catalog(): ResponseEntity<AiCatalog> {
        val entries = registrations.active().map { AiCatalog.Entry("urn:air:medical-portal.example:${it.id}", AGENT_CARD_TYPE, it.agentCard) }
        return ResponseEntity.ok().contentType(CATALOG_TYPE).body(AiCatalog("0.9", entries))
    }

    private fun Any?.isText() = this is String && isNotBlank()

    private fun reject(reason: String): Nothing = throw ResponseStatusException(HttpStatus.BAD_REQUEST, reason)

    private companion object {
        const val LEASE_TOKEN = "X-Registry-Lease-Token"
        const val AGENT_CARD_TYPE = "application/a2a-agent-card+json"
        val CATALOG_TYPE: MediaType = MediaType.parseMediaType("application/ai-catalog+json")
        val ID = Regex("[a-zA-Z0-9][a-zA-Z0-9._-]{0,127}")
        val TTL_SECONDS = 10L..3600L
    }
}
