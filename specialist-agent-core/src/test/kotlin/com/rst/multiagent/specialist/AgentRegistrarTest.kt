package com.rst.multiagent.specialist

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.rst.multiagent.shared.AgentCardJson
import com.sun.net.httpserver.HttpServer
import org.a2aproject.sdk.server.requesthandlers.RequestHandler
import org.a2aproject.sdk.spec.AgentCapabilities
import org.a2aproject.sdk.spec.AgentCard
import org.a2aproject.sdk.spec.AgentInterface
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.springframework.ai.agent.a2a.server.autoconfigure.AdvertisedAgent
import org.springframework.boot.test.context.runner.ApplicationContextRunner
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

class AgentRegistrarTest {

    private val objectMapper = jacksonObjectMapper()
    private val card = AgentCard.builder()
        .name("dentist-agent-service").description("Dentist").version("0.1.0")
        .capabilities(AgentCapabilities.builder().build())
        .defaultInputModes(listOf("text/plain")).defaultOutputModes(listOf("text/plain")).skills(emptyList())
        .supportedInterfaces(listOf(AgentInterface("HTTP+JSON", "http://localhost:9081", null, "1.0")))
        .build()

    private val registry = RegistryStub()
    private var registrar = registrar(registry.port)

    private fun registrar(port: Int) =
        AgentRegistrar(card, "http://localhost:$port", Duration.ofSeconds(15), Duration.ofMillis(20))

    @AfterEach
    fun stop() {
        registrar.stop()
        registry.close()
    }

    @Test
    fun `registers with its card, sends heartbeats and unregisters`() {
        registrar.start()
        await { registry.calls.size >= 4 }
        registrar.stop()

        assertEquals("POST /v1/agents null", registry.calls.first())
        assertEquals(setOf("POST /v1/agents/dentist-agent-service/heartbeat token-1"), registry.calls.drop(1).dropLast(1).toSet())
        assertEquals("DELETE /v1/agents/dentist-agent-service token-1", registry.calls.last())
        val request = objectMapper.readTree(registry.bodies.first())
        assertEquals("dentist-agent-service", request["id"].asText())
        assertEquals(15, request["ttlSeconds"].asInt())
        assertEquals("http://localhost:9081", AgentCardJson.read(request["agentCard"].toString()).supportedInterfaces().single().url())

        val calls = registry.calls.size
        Thread.sleep(100)
        assertEquals(calls, registry.calls.size, "No calls after the stop")
    }

    @Test
    fun `registers again when the registry no longer knows it`() {
        registrar.start()
        await { registry.registrations.get() == 1 }
        for (status in listOf(404, 401)) {
            val before = registry.registrations.get()
            registry.heartbeatStatus = status
            await { registry.registrations.get() > before }
            registry.heartbeatStatus = 200
            await { registry.calls.last().endsWith("heartbeat token-${registry.registrations.get()}") }
        }
    }

    @Test
    fun `keeps trying until the registry takes the registration`() {
        registry.registrationStatus = 503
        registrar.start()
        await { registry.calls.size >= 3 }
        assertTrue(registry.calls.all { it == "POST /v1/agents null" })
        registry.registrationStatus = 201
        await { registry.calls.last().endsWith("heartbeat token-1") }
    }

    @Test
    fun `starts and stops without a registry and finds it later`() {
        val port = registry.port
        registry.close()
        registrar = registrar(port)
        registrar.start()
        Thread.sleep(100)
        assertTrue(registrar.isRunning)

        RegistryStub(port).use { later ->
            await { later.registrations.get() == 1 }
        }
        val started = System.nanoTime()
        registrar.stop()
        assertTrue(Duration.ofNanos(System.nanoTime() - started) < Duration.ofSeconds(5))
        assertFalse(registrar.isRunning)
    }

    @Test
    fun `is only there with the URL of a registry`() {
        val url = "http://localhost:${registry.port}"
        val runner = ApplicationContextRunner().withBean(AgentRegistration::class.java)
            .withBean(AdvertisedAgent::class.java, { AdvertisedAgent(card, mock(RequestHandler::class.java)) })
            .withBean(SpecialistAgentProperties::class.java, { SpecialistAgentProperties("dentist-agent-service", "dentist", "Zahnarzt", "dentist", emptyList(), registryUrl = url) })
        runner.run { assertEquals(0, it.getBeansOfType(AgentRegistrar::class.java).size) }
        runner.withPropertyValues("app.specialist.registry-url=$url").run {
            assertTrue(it.getBean(AgentRegistrar::class.java).isRunning)
            await { registry.registrations.get() == 1 }
        }
        assertEquals("DELETE /v1/agents/dentist-agent-service token-1", registry.calls.last())
    }

    private fun await(condition: () -> Boolean) {
        val deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos()
        while (!condition()) {
            check(System.nanoTime() < deadline) { "Timed out, calls so far: ${registry.calls.takeLast(10)}" }
            Thread.sleep(5)
        }
    }

    /** The registrations it has given out are numbered, and so are their tokens. */
    private class RegistryStub(port: Int = 0) : AutoCloseable {
        val calls = CopyOnWriteArrayList<String>()
        val bodies = CopyOnWriteArrayList<String>()
        val registrations = AtomicInteger()

        @Volatile
        var registrationStatus = 201

        @Volatile
        var heartbeatStatus = 200

        private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0).apply {
            createContext("/") { exchange ->
                bodies += exchange.requestBody.readBytes().decodeToString()
                val path = exchange.requestURI.path
                val (status, body) = when {
                    exchange.requestMethod == "DELETE" -> 204 to ""
                    path.endsWith("/heartbeat") -> heartbeatStatus to "{}"
                    registrationStatus == 201 -> 201 to """{"leaseToken":"token-${registrations.incrementAndGet()}"}"""
                    else -> registrationStatus to "{}"
                }
                calls += "${exchange.requestMethod} $path ${exchange.requestHeaders.getFirst("X-Registry-Lease-Token")}"
                exchange.sendResponseHeaders(status, if (body.isEmpty()) -1 else body.length.toLong())
                exchange.responseBody.use { it.write(body.toByteArray()) }
            }
            start()
        }

        val port = server.address.port

        override fun close() = server.stop(0)
    }
}
