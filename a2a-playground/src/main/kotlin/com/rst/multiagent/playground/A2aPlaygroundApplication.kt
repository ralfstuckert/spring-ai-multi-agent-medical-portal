package com.rst.multiagent.playground

import com.rst.multiagent.shared.A2AEnvelope
import com.rst.multiagent.shared.A2aSdkSupport
import com.rst.multiagent.shared.ConversationChannel
import io.a2a.client.http.A2ACardResolver
import io.a2a.client.transport.rest.RestTransport
import io.a2a.client.transport.spi.interceptors.ClientCallContext
import io.a2a.spec.MessageSendParams
import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.SpringApplication
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.ConfigurableApplicationContext
import org.springframework.stereotype.Component
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.UUID

@SpringBootApplication
class A2aPlaygroundApplication

fun main(args: Array<String>) {
    runApplication<A2aPlaygroundApplication>(*args)
}

@Component
class PlaygroundRunner(
    private val context: ConfigurableApplicationContext,
) : ApplicationRunner {

    override fun run(args: ApplicationArguments) {
        val agentUrl = args.getOptionValues("agent-url")?.firstOrNull()
        if (agentUrl.isNullOrBlank()) {
            println("Usage: --agent-url=http://localhost:8081 [--conversation-id=<id>] [--message=<text>]")
            exit()
            return
        }

        val conversationId = args.getOptionValues("conversation-id")?.firstOrNull() ?: UUID.randomUUID().toString()
        val initialMessage = args.getOptionValues("message")?.firstOrNull()
        val card = A2ACardResolver(agentUrl).agentCard
        val transport = RestTransport(card)

        println("Agent: ${card.name()} -> ${card.description()}")
        println("URL: ${card.url()}")
        println("Conversation: $conversationId")

        if (!initialMessage.isNullOrBlank()) {
            sendOnce(transport, conversationId, initialMessage)
            transport.close()
            exit()
            return
        }

        val reader = BufferedReader(InputStreamReader(System.`in`))
        while (true) {
            print("> ")
            val line = reader.readLine() ?: break
            if (line.equals("quit", ignoreCase = true) || line.equals("exit", ignoreCase = true)) {
                break
            }
            if (line.isBlank()) {
                continue
            }
            sendOnce(transport, conversationId, line)
        }

        transport.close()
        exit()
    }

    private fun sendOnce(
        transport: RestTransport,
        conversationId: String,
        message: String,
    ) {
        val reply = A2aSdkSupport.toAgentReply(
            transport.sendMessage(
                MessageSendParams(
                    A2aSdkSupport.toSdkMessage(
                        A2AEnvelope(
                            conversationId = conversationId,
                            latestUserMessage = message,
                            channel = ConversationChannel.REST,
                        ),
                    ),
                    null,
                    emptyMap(),
                ),
                ClientCallContext(emptyMap<String, Any>(), emptyMap<String, String>()),
            ),
        )

        println("assistant> ${reply.assistantMessage}")
        if (reply.recommendations.isNotEmpty()) {
            reply.recommendations.forEachIndexed { index, option ->
                println("  ${index + 1}. ${option.title} | ${option.start} | ${option.priceLabel}")
            }
        }
        reply.booking?.let {
            println("booking> ${it.reference} | ${it.summary}")
        }
    }

    private fun exit() {
        SpringApplication.exit(context)
    }
}
