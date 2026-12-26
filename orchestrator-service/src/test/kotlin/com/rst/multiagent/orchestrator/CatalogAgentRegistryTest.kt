package com.rst.multiagent.orchestrator

import com.sun.net.httpserver.HttpServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.net.InetAddress
import java.net.InetSocketAddress

class CatalogAgentRegistryTest {

    private var status = 200
    private var body = catalog()
    private val sentTo = mutableListOf<String>()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/.well-known/ai-catalog.json") { exchange ->
            exchange.sendResponseHeaders(status, body.toByteArray().size.toLong())
            exchange.responseBody.use { it.write(body.toByteArray()) }
        }
        // Two addresses of the same agent
        for (address in listOf("/old", "/new")) {
            createContext("$address/message:send") { exchange ->
                sentTo += address
                val task = """{"task":{"id":"t","contextId":"c","status":{"state":"TASK_STATE_COMPLETED"}}}""".toByteArray()
                exchange.responseHeaders.add("Content-Type", "application/json")
                exchange.sendResponseHeaders(200, task.size.toLong())
                exchange.responseBody.use { it.write(task) }
            }
        }
        start()
    }
    private val url = "http://localhost:${server.address.port}"
    private val registry = CatalogAgentRegistry(OrchestratorProperties(registryUrl = url))
    private val client = HttpA2aAgentClient(registry)

    @AfterEach
    fun stop() {
        client.close()
        server.stop(0)
    }

    private fun catalog(vararg entries: String) = """{"specVersion":"0.9","entries":[${entries.joinToString()}]}"""

    private fun entry(name: String, address: String = "http://localhost:1", binding: String = "HTTP+JSON", type: String = "application/a2a-agent-card+json") =
        """{"identifier":"urn:air:medical-portal.example:$name","type":"$type","data":{"name":"$name","description":"$name","version":"1",
           "capabilities":{},"defaultInputModes":["text/plain"],"defaultOutputModes":["text/plain"],"skills":[],
           "supportedInterfaces":[{"url":"$address","protocolBinding":"$binding","protocolVersion":"1.0"}]}}"""

    private fun names() = client.availableAgents().map { it.name() }

    /** Only the address counts here: the stub gives no reply the client could read. */
    private fun sendToOphthalmologist() = runCatching { client.send("ophthalmologist-agent-service", "c", "Hallo", null) }

    @Test
    fun `follows agents that come and go`() {
        assertEquals(emptyList<String>(), names())
        body = catalog(entry("ophthalmologist-agent-service"))
        assertEquals(listOf("ophthalmologist-agent-service"), names())
        body = catalog(entry("ophthalmologist-agent-service"), entry("dentist-agent-service"))
        assertEquals(listOf("dentist-agent-service", "ophthalmologist-agent-service"), names())
        body = catalog(entry("dentist-agent-service"))
        assertEquals(listOf("dentist-agent-service"), names())
    }

    @Test
    fun `talks to the agent at its new address`() {
        body = catalog(entry("ophthalmologist-agent-service", "$url/old"))
        client.availableAgents()
        sendToOphthalmologist()
        body = catalog(entry("ophthalmologist-agent-service", "$url/new"))
        client.availableAgents()
        sendToOphthalmologist()
        assertEquals(listOf("/old", "/new"), sentTo)
    }

    @Test
    fun `skips entries it cannot use`() {
        body = catalog(
            entry("mcp-server", type = "application/mcp-server+json"),
            entry("grpc-agent", binding = "GRPC"),
            """{"identifier":"broken","type":"application/a2a-agent-card+json","data":{"name":7,"skills":"none"}}""",
            """{"identifier":"elsewhere","type":"application/a2a-agent-card+json","url":"http://localhost:1/card"}""",
            entry("ophthalmologist-agent-service"),
        )
        assertEquals(listOf("ophthalmologist-agent-service"), names())
    }

    @Test
    fun `goes on with the agents known last while the registry does not answer`() {
        body = catalog(entry("ophthalmologist-agent-service"))
        names()
        status = 503
        assertEquals(listOf("ophthalmologist-agent-service"), names())
        status = 200
        body = "{}"
        assertEquals(listOf("ophthalmologist-agent-service"), names())
        server.stop(0)
        assertEquals(listOf("ophthalmologist-agent-service"), names())
    }

    @Test
    fun `knows no agents if the registry never answered`() {
        server.stop(0)
        assertEquals(emptyList<String>(), names())
    }
}
