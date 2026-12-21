package com.rst.multiagent.playground

import com.rst.multiagent.shared.A2aProtocol
import com.rst.multiagent.shared.A2aRestClient
import org.a2aproject.sdk.spec.TaskState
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
        val client = A2aRestClient(A2aRestClient.discover(agentUrl))
        val card = client.agentCard

        println("Agent: ${card.name()} -> ${card.description()}")
        println("URL: ${card.supportedInterfaces().joinToString { "${it.url()} (${it.protocolBinding()} ${it.protocolVersion()})" }}")
        println("Conversation: $conversationId")

        if (!initialMessage.isNullOrBlank()) {
            sendOnce(client, conversationId, initialMessage)
            client.close()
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
            sendOnce(client, conversationId, line)
        }

        client.close()
        exit()
    }

    /** The task waiting for the next message; a new task begins once it completed. */
    private var waitingTaskId: String? = null

    private fun sendOnce(
        client: A2aRestClient,
        conversationId: String,
        message: String,
    ) {
        val task = client.send(message, conversationId, waitingTaskId)
        val reply = A2aProtocol.readReply(task)
        waitingTaskId = task.id().takeIf { task.status().state() == TaskState.TASK_STATE_INPUT_REQUIRED }

        println("task> ${task.id()} | ${task.status().state()}")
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
