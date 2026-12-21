package com.rst.multiagent.shared

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.a2aproject.sdk.spec.Artifact
import org.a2aproject.sdk.spec.DataPart
import org.a2aproject.sdk.spec.Message
import org.a2aproject.sdk.spec.Part
import org.a2aproject.sdk.spec.Task
import org.a2aproject.sdk.spec.TaskState
import org.a2aproject.sdk.spec.TextPart
import java.util.UUID

/**
 * How the portal speaks A2A 1.0 between the orchestrator and the specialist agents: the
 * patient message is a text part, and each reply of an agent is a text part with the
 * reply and a data part with its structured content, an [AgentReply].
 */
object A2aProtocol {

    /** Metadata of the data part carrying an [AgentReply]. */
    val AGENT_REPLY_METADATA: Map<String, Any> = mapOf("kind" to "agent-reply")

    private val objectMapper = jacksonObjectMapper()

    fun userMessage(text: String, contextId: String, taskId: String?): Message =
        Message.builder()
            .role(Message.Role.ROLE_USER)
            .messageId(UUID.randomUUID().toString())
            .contextId(contextId)
            .taskId(taskId)
            .parts(TextPart(text, null))
            .build()

    fun replyParts(reply: AgentReply): List<Part<*>> = listOf(
        TextPart(reply.assistantMessage, null),
        DataPart(objectMapper.convertValue(reply, Map::class.java), AGENT_REPLY_METADATA),
    )

    fun replyArtifact(reply: AgentReply): Artifact =
        Artifact.builder()
            .artifactId(UUID.randomUUID().toString())
            .name("agent-reply")
            .parts(replyParts(reply))
            .build()

    fun text(parts: List<Part<*>>): String =
        parts.filterIsInstance<TextPart>().joinToString("\n") { it.text() }

    /**
     * The reply of an agent in a task: the latest status message while the task waits
     * for input, the last artifact once it completed.
     */
    fun readReply(task: Task): AgentReply {
        val parts = when (task.status().state()) {
            TaskState.TASK_STATE_INPUT_REQUIRED -> task.status().message()?.parts()
            TaskState.TASK_STATE_COMPLETED -> task.artifacts()?.lastOrNull()?.parts()
            else -> null
        } ?: throw IllegalStateException("Task ${task.id()} has no reply in state ${task.status().state()}")
        return readReply(parts)
    }

    /** The [AgentReply] in the data part of a reply. */
    fun readReply(parts: List<Part<*>>): AgentReply {
        val data = parts.filterIsInstance<DataPart>().lastOrNull()
            ?: throw IllegalStateException("The reply has no agent reply data")
        return objectMapper.convertValue(data.data(), AgentReply::class.java)
    }
}
