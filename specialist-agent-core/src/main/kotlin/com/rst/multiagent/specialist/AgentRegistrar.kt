package com.rst.multiagent.specialist

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.rst.multiagent.shared.AgentCardJson
import org.a2aproject.sdk.spec.AgentCard
import org.slf4j.LoggerFactory
import org.springframework.context.SmartLifecycle
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Keeps the agent registered at the registry while it runs. It starts after the web server
 * and stops before it, so that a registered agent can be reached. The agent works without
 * the registry too: registering is tried again with every heartbeat.
 */
class AgentRegistrar(
    private val agentCard: AgentCard,
    registryUrl: String,
    private val ttl: Duration,
    private val heartbeatInterval: Duration,
) : SmartLifecycle {

    private val log = LoggerFactory.getLogger(javaClass)
    private val objectMapper = jacksonObjectMapper()
    private val agentsUrl = "${registryUrl.removeSuffix("/")}/v1/agents"
    private val http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(TIMEOUT).build()

    @Volatile
    private var heartbeats: ScheduledExecutorService? = null

    @Volatile
    private var leaseToken: String? = null

    /** The last problem in the log, to report a lasting one only once. */
    private var problem: String? = null

    override fun isRunning() = heartbeats != null

    override fun start() {
        heartbeats = Executors.newSingleThreadScheduledExecutor(Thread.ofVirtual().name("agent-registrar").factory()).also {
            it.scheduleWithFixedDelay(::keepRegistered, 0, heartbeatInterval.toMillis(), TimeUnit.MILLISECONDS)
        }
    }

    override fun stop() {
        val running = heartbeats ?: return
        running.shutdown()
        // A registration still under way would otherwise outlive the agent
        running.awaitTermination(TIMEOUT.toMillis() * 2, TimeUnit.MILLISECONDS)
        heartbeats = null
        val token = leaseToken ?: return
        leaseToken = null
        runCatching { send("DELETE", "/${agentCard.name()}", token) }
            .onFailure { log.info("Could not unregister, the registration expires by itself: {}", it.toString()) }
    }

    private fun keepRegistered() {
        // An exception would end the heartbeats
        runCatching {
            if (leaseToken?.let(::renew) != true) register()
        }.onFailure { report("The registry at $agentsUrl does not answer: $it") }
    }

    /** False if the registry no longer knows the registration, as after its restart. */
    private fun renew(token: String): Boolean {
        val response = send("POST", "/${agentCard.name()}/heartbeat", token)
        return when (response.statusCode()) {
            200 -> true.also { problem = null }
            401, 404 -> false.also { leaseToken = null }
            else -> true.also { report("The registry refuses the heartbeat: ${response.statusCode()} ${response.body()}") }
        }
    }

    private fun register() {
        val request = mapOf(
            "id" to agentCard.name(),
            "ttlSeconds" to ttl.toSeconds(),
            "agentCard" to objectMapper.readTree(AgentCardJson.write(agentCard)),
        )
        val response = send("POST", body = objectMapper.writeValueAsString(request))
        if (response.statusCode() == 201) {
            leaseToken = objectMapper.readTree(response.body())["leaseToken"].asText()
            problem = null
            log.info("Registered as {} at {}", agentCard.name(), agentsUrl)
        } else {
            report("The registry refuses the registration: ${response.statusCode()} ${response.body()}")
        }
    }

    private fun send(method: String, path: String = "", token: String? = null, body: String? = null): HttpResponse<String> {
        val request = HttpRequest.newBuilder(URI(agentsUrl + path))
            .timeout(TIMEOUT)
            .method(method, body?.let(HttpRequest.BodyPublishers::ofString) ?: HttpRequest.BodyPublishers.noBody())
        body?.let { request.header("Content-Type", "application/json") }
        token?.let { request.header("X-Registry-Lease-Token", it) }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString())
    }

    private fun report(newProblem: String) {
        if (newProblem != problem) log.warn("{} Trying again every {} s.", newProblem, heartbeatInterval.toSeconds())
        problem = newProblem
    }

    private companion object {
        val TIMEOUT: Duration = Duration.ofSeconds(2)
    }
}
