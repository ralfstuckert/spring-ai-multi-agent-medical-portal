package com.rst.multiagent.registry

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Component
import org.springframework.web.server.ResponseStatusException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class Registration(
    val id: String,
    /** As the agent sent it, with the fields the registry does not know. */
    val agentCard: Map<String, Any?>,
    val ttl: Duration,
    /** Known only to the agent, which needs it to change its registration. */
    val leaseToken: String,
    val expiresAt: Instant,
)

/**
 * The registrations, in memory: after a restart the agents register again. A registration
 * counts until it expires, unless the agent renews it.
 */
@Component
class AgentRegistrations(private val clock: Clock) {

    private val log = LoggerFactory.getLogger(javaClass)
    private val registrations = ConcurrentHashMap<String, Registration>()

    /** All agents whose registration has not expired, by ID. */
    fun active(): List<Registration> = registrations.values.filterNot(::expired).sortedBy { it.id }

    /** Registers the agent; an earlier registration of the same ID no longer counts, nor does its token. */
    fun register(id: String, agentCard: Map<String, Any?>, ttl: Duration): Registration {
        registrations.values.removeIf(::expired)
        val registration = Registration(id, agentCard, ttl, UUID.randomUUID().toString(), clock.instant() + ttl)
        val replaced = registrations.put(id, registration)
        log.info(if (replaced == null) "{} registered" else "{} registered again and replaces its earlier registration", id)
        return registration
    }

    fun renew(id: String, leaseToken: String?): Registration =
        change(id, leaseToken) { it.copy(expiresAt = clock.instant() + it.ttl) }!!

    fun remove(id: String, leaseToken: String?) {
        change(id, leaseToken) { null }
        log.info("{} unregistered", id)
    }

    private fun change(id: String, leaseToken: String?, change: (Registration) -> Registration?): Registration? =
        // Atomic, so that a late heartbeat never brings back a registration that was replaced
        registrations.compute(id) { _, current ->
            if (current == null || expired(current)) {
                throw ResponseStatusException(HttpStatus.NOT_FOUND, "Agent $id is not registered.")
            }
            if (current.leaseToken != leaseToken) {
                throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "The lease token of agent $id is missing or wrong.")
            }
            change(current)
        }

    private fun expired(registration: Registration) = !clock.instant().isBefore(registration.expiresAt)
}
