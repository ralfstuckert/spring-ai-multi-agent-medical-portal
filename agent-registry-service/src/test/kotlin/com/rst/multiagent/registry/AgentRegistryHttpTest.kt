package com.rst.multiagent.registry

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.server.LocalServerPort
import tools.jackson.databind.JsonNode
import tools.jackson.databind.json.JsonMapper
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AgentRegistryHttpTest(@LocalServerPort private val port: Int) {

    private val http = HttpClient.newHttpClient()
    private val json = JsonMapper.builder().build()
    private val tokens = mutableMapOf<String, String>()

    @AfterEach
    fun unregister() = tokens.forEach { (id, token) -> call("DELETE", "/v1/agents/$id", token = token) }

    private fun call(method: String, path: String, body: String? = null, token: String? = null): HttpResponse<String> {
        val request = HttpRequest.newBuilder(URI("http://127.0.0.1:$port$path")).header("Content-Type", "application/json")
            .method(method, body?.let(HttpRequest.BodyPublishers::ofString) ?: HttpRequest.BodyPublishers.noBody())
        token?.let { request.header("X-Registry-Lease-Token", it) }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString())
    }

    private fun card(name: String) =
        """{"name":"$name","supportedInterfaces":[{"url":"http://localhost:1","protocolBinding":"HTTP+JSON"}],"futureField":{"kept":[1,null]}}"""

    private fun register(id: String, ttl: Int = 15, card: String = card(id)): HttpResponse<String> =
        call("POST", "/v1/agents", """{"id":"$id","ttlSeconds":$ttl,"agentCard":$card}""").also {
            if (it.statusCode() == 201) tokens[id] = json.readTree(it.body())["leaseToken"].asString()
        }

    private fun catalog(): JsonNode = json.readTree(call("GET", "/.well-known/ai-catalog.json").body())

    @Test
    fun `lists registered agents as AI Catalog with their complete cards`() {
        assertEquals(201, register("ophthalmologist-agent-service").statusCode())
        assertEquals(201, register("dentist-agent-service").statusCode())

        val response = call("GET", "/.well-known/ai-catalog.json")
        assertEquals("application/ai-catalog+json", response.headers().firstValue("Content-Type").get())
        val catalog = json.readTree(response.body())
        assertEquals("0.9", catalog["specVersion"].asString())
        assertEquals(
            listOf("urn:air:medical-portal.example:dentist-agent-service", "urn:air:medical-portal.example:ophthalmologist-agent-service"),
            catalog["entries"].toList().map { it["identifier"].asString() },
        )
        catalog["entries"].forEach { assertEquals("application/a2a-agent-card+json", it["type"].asString()) }
        assertEquals(json.readTree(card("ophthalmologist-agent-service")), catalog["entries"][1]["data"])
        assertEquals(2, tokens.size)
        tokens.values.forEach { assertFalse(it in response.body()) }
    }

    @Test
    fun `is a valid catalog without agents`() {
        assertEquals(json.readTree("""{"specVersion":"0.9","entries":[]}"""), catalog())
    }

    @Test
    fun `renews and removes a registration with its token only`() {
        register("ophthalmologist-agent-service")
        val token = tokens.getValue("ophthalmologist-agent-service")

        assertEquals(200, call("POST", "/v1/agents/ophthalmologist-agent-service/heartbeat", token = token).statusCode())
        assertEquals(401, call("POST", "/v1/agents/ophthalmologist-agent-service/heartbeat").statusCode())
        val refused = call("DELETE", "/v1/agents/ophthalmologist-agent-service", token = "wrong")
        assertEquals(401, refused.statusCode())
        assertEquals("The lease token of agent ophthalmologist-agent-service is missing or wrong.", json.readTree(refused.body())["detail"].asString())
        assertEquals(1, catalog()["entries"].size())

        assertEquals(204, call("DELETE", "/v1/agents/ophthalmologist-agent-service", token = token).statusCode())
        assertEquals(0, catalog()["entries"].size())
        assertEquals(404, call("POST", "/v1/agents/ophthalmologist-agent-service/heartbeat", token = token).statusCode())
        assertEquals(404, call("DELETE", "/v1/agents/ophthalmologist-agent-service", token = token).statusCode())
    }

    @Test
    fun `rejects an invalid registration and says why`() {
        val url = """"supportedInterfaces":[{"url":"http://localhost:1"}]"""
        mapOf(
            register("ophthalmologist agent") to "id",
            register("ophthalmologist-agent-service", ttl = 9) to "ttlSeconds",
            register("ophthalmologist-agent-service", ttl = 3601) to "ttlSeconds",
            register("ophthalmologist-agent-service", card = "null") to "agentCard",
            register("ophthalmologist-agent-service", card = "{$url}") to "agentCard.name",
            register("ophthalmologist-agent-service", card = """{"name":"ophthalmologist-agent-service"}""") to "supportedInterfaces",
            register("ophthalmologist-agent-service", card = """{"name":"ophthalmologist-agent-service","supportedInterfaces":[{}]}""") to "supportedInterfaces",
        ).forEach { (response, reason) ->
            assertEquals(400, response.statusCode(), reason)
            assertTrue(reason in json.readTree(response.body())["detail"].asString(), response.body())
        }
        assertEquals(400, call("POST", "/v1/agents", "{").statusCode())
        assertEquals(0, catalog()["entries"].size())
    }

    @Test
    fun `reports its health`() = assertEquals(200, call("GET", "/actuator/health").statusCode())
}
