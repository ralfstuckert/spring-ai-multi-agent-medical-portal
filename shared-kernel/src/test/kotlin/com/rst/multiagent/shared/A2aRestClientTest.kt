package com.rst.multiagent.shared

import com.sun.net.httpserver.HttpServer
import org.a2aproject.sdk.spec.AgentCapabilities
import org.a2aproject.sdk.spec.AgentCard
import org.a2aproject.sdk.spec.AgentInterface
import org.a2aproject.sdk.spec.TaskState
import org.a2aproject.sdk.spec.TransportProtocol
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger

class A2aRestClientTest {

    private val server = HttpServer.create(InetSocketAddress("localhost", 0), 0)
    private val reads = AtomicInteger()

    @AfterEach
    fun stop() = server.stop(0)

    @Test
    fun `reads a task still at work again until it waits for input`() {
        server.createContext("/message:send") { exchange ->
            exchange.respond("""{"task":{"id":"t-1","contextId":"c-1","status":{"state":"TASK_STATE_WORKING"}}}""")
        }
        server.createContext("/tasks/t-1") { exchange ->
            val state = if (reads.incrementAndGet() < 3) "TASK_STATE_WORKING" else "TASK_STATE_INPUT_REQUIRED"
            exchange.respond("""{"id":"t-1","contextId":"c-1","status":{"state":"$state"}}""")
        }
        server.start()

        val task = A2aRestClient(card("http://localhost:${server.address.port}")).use { it.send("Hallo", "c-1") }

        assertEquals(TaskState.TASK_STATE_INPUT_REQUIRED, task.status().state())
        assertEquals(3, reads.get())
    }

    private fun com.sun.net.httpserver.HttpExchange.respond(json: String) {
        val body = json.toByteArray()
        responseHeaders.add("Content-Type", "application/json")
        sendResponseHeaders(200, body.size.toLong())
        responseBody.use { it.write(body) }
    }

    private fun card(url: String): AgentCard =
        AgentCard.builder()
            .name("stub")
            .description("Stub agent")
            .version("0.1.0")
            .capabilities(AgentCapabilities.builder().build())
            .defaultInputModes(listOf("text/plain"))
            .defaultOutputModes(listOf("text/plain"))
            .skills(emptyList())
            .supportedInterfaces(listOf(AgentInterface(TransportProtocol.HTTP_JSON.asString(), url, null, "1.0")))
            .build()
}
