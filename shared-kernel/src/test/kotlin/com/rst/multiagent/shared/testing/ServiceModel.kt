package com.rst.multiagent.shared.testing

import com.sun.net.httpserver.HttpServer
import org.springframework.ai.chat.model.ChatModel
import org.springframework.boot.WebApplicationType
import org.springframework.boot.autoconfigure.EnableAutoConfiguration
import org.springframework.boot.builder.SpringApplicationBuilder
import org.springframework.context.ApplicationContext
import org.springframework.core.env.StandardEnvironment
import org.springframework.core.env.SystemEnvironmentPropertySource
import tools.jackson.databind.json.JsonMapper
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

/** Takes the place of the Claude API and always gives the same answer. */
class ClaudeStub(content: String, stopReason: String = "end_turn") : AutoCloseable {
    /** The bodies of the requests. */
    val requests = CopyOnWriteArrayList<String>()

    private val answer = """
        {"id":"msg_1","type":"message","role":"assistant","model":"claude-haiku-5-5","content":[$content],
        "stop_reason":"$stopReason","stop_sequence":null,"usage":{"input_tokens":1,"output_tokens":1}}
    """.trimIndent().toByteArray()

    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        createContext("/v1/messages") { exchange ->
            requests += exchange.requestBody.readBytes().decodeToString()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, answer.size.toLong())
            exchange.responseBody.use { it.write(answer) }
        }
        start()
    }

    val url = "http://localhost:${server.address.port}"

    override fun close() = server.stop(0)

    companion object {
        /** Claude thinks before it answers; the text of the thinking stays empty by default. */
        fun thinking(text: String) = ClaudeStub(
            """{"type":"thinking","thinking":"","signature":"c2ln"},{"type":"text","text":${JsonMapper().writeValueAsString(text)}}""",
        )

        fun refusing() = ClaudeStub("", stopReason = "refusal")
    }
}

/**
 * The language model as the `application.yml` of the service sets it up, with only
 * [environment] as environment variables: the keys of the machine do not count.
 */
object ServiceModel {
    @EnableAutoConfiguration
    class Models

    fun <T> use(environment: Map<String, String>, vararg properties: String, block: (ApplicationContext) -> T): T =
        SpringApplicationBuilder(Models::class.java)
            .web(WebApplicationType.NONE)
            .environment(MachineIndependent(environment))
            .run(
                "--spring.config.location=file:src/main/resources/application.yml",
                "--spring.datasource.url=jdbc:h2:mem:models;DB_CLOSE_DELAY=-1",
                "--spring.flyway.enabled=false",
                *properties.map { "--$it" }.toTypedArray(),
            )
            .use(block)

    /** Class and model name of every chat model of the service. */
    fun chatModels(environment: Map<String, String>): List<Pair<String, String?>> = use(environment) { context ->
        context.getBeansOfType(ChatModel::class.java).values.map { it.javaClass.simpleName to it.options.model }
    }

    /** Claude is chosen and answered by [stub]. */
    fun <T> useClaude(stub: ClaudeStub, block: (ChatModel) -> T): T =
        use(mapOf("MEDICAL_LLM" to "anthropic", "ANTHROPIC_API_KEY" to "test"), "spring.ai.anthropic.base-url=${stub.url}") {
            block(it.getBean(ChatModel::class.java))
        }

    private class MachineIndependent(variables: Map<String, String>) : StandardEnvironment() {
        init {
            propertySources.replace(
                SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME,
                SystemEnvironmentPropertySource(SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, variables),
            )
        }
    }
}
