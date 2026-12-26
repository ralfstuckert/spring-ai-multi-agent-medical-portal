package com.rst.multiagent.registry

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.web.server.ResponseStatusException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.Callable
import java.util.concurrent.Executors

class AgentRegistrationsTest {

    private var now = Instant.parse("2026-12-26T10:00:00Z")
    private val registrations = AgentRegistrations(object : Clock() {
        override fun instant() = now
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId) = this
    })
    private val ttl = Duration.ofSeconds(15)

    private fun register(id: String = "ophthalmologist-agent-service", version: String = "1") = registrations.register(id, mapOf("version" to version), ttl)

    private fun ids() = registrations.active().map { it.id }

    private fun status(call: () -> Unit) = assertThrows<ResponseStatusException>(call).statusCode.value()

    private fun pass(seconds: Long) {
        now = now.plusSeconds(seconds)
    }

    @Test
    fun `lists registered agents by ID`() {
        register("ophthalmologist-agent-service")
        register("dentist-agent-service")
        assertEquals(listOf("dentist-agent-service", "ophthalmologist-agent-service"), ids())
    }

    @Test
    fun `forgets an agent without heartbeats when its time is over`() {
        val token = register().leaseToken
        pass(14)
        assertEquals(listOf("ophthalmologist-agent-service"), ids())
        pass(1)
        assertEquals(emptyList<String>(), ids())
        assertEquals(404, status { registrations.renew("ophthalmologist-agent-service", token) })
        assertEquals(404, status { registrations.remove("ophthalmologist-agent-service", token) })
    }

    @Test
    fun `keeps an agent that sends heartbeats`() {
        val token = register().leaseToken
        repeat(12) {
            pass(5)
            assertEquals(now + ttl, registrations.renew("ophthalmologist-agent-service", token).expiresAt)
        }
        assertEquals(listOf("ophthalmologist-agent-service"), ids())
    }

    @Test
    fun `replaces the registration of a restarted agent`() {
        val old = register(version = "1").leaseToken
        val new = register(version = "2").leaseToken

        assertNotEquals(old, new)
        assertEquals("2", registrations.active().single().agentCard["version"])
        assertEquals(401, status { registrations.renew("ophthalmologist-agent-service", old) })
        assertEquals(401, status { registrations.remove("ophthalmologist-agent-service", old) })
        registrations.renew("ophthalmologist-agent-service", new)
    }

    @Test
    fun `removes an agent only with its token`() {
        val token = register().leaseToken
        assertEquals(401, status { registrations.remove("ophthalmologist-agent-service", "wrong") })
        assertEquals(401, status { registrations.remove("ophthalmologist-agent-service", null) })
        assertEquals(listOf("ophthalmologist-agent-service"), ids())

        registrations.remove("ophthalmologist-agent-service", token)
        assertEquals(emptyList<String>(), ids())
        assertEquals(404, status { registrations.remove("ophthalmologist-agent-service", token) })
    }

    @Test
    fun `leaves exactly one valid token when an agent registers many times at once`() {
        val tokens = Executors.newFixedThreadPool(8).use { pool ->
            pool.invokeAll(List(200) { Callable { register().leaseToken } }).map { it.get() }
        }
        assertEquals(1, tokens.count { runCatching { registrations.renew("ophthalmologist-agent-service", it) }.isSuccess })
        assertEquals(listOf("ophthalmologist-agent-service"), ids())
    }
}
