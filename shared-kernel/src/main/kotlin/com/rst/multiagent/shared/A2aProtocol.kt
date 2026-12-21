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

    /** A patient message; with [ui] it announces a renderer of A2UI surfaces. */
    fun userMessage(text: String, contextId: String, taskId: String?, ui: Boolean = false): Message =
        message(TextPart(text, null), contextId, taskId, ui)

    /** A click of the patient on an A2UI surface; clicks always come from a renderer. */
    fun actionMessage(action: A2ui.Action, surfaceId: String, contextId: String, taskId: String?): Message =
        message(A2ui.actionPart(surfaceId, action.name, action.context), contextId, taskId, ui = true)

    private fun message(part: Part<*>, contextId: String, taskId: String?, ui: Boolean): Message =
        Message.builder()
            .role(Message.Role.ROLE_USER)
            .messageId(UUID.randomUUID().toString())
            .contextId(contextId)
            .taskId(taskId)
            .parts(part)
            .apply { if (ui) metadata(A2ui.rendererCapabilities) }
            .build()

    /** The parts of a reply: its text, its data and, if wanted, its A2UI surface. */
    fun replyParts(reply: AgentReply, surface: List<Map<String, Any?>> = emptyList()): List<Part<*>> = listOf(
        TextPart(reply.assistantMessage, null),
        DataPart(objectMapper.convertValue(reply, Map::class.java), AGENT_REPLY_METADATA),
    ) + A2ui.messageParts(surface)

    fun replyArtifact(reply: AgentReply, surface: List<Map<String, Any?>> = emptyList()): Artifact =
        Artifact.builder()
            .artifactId(UUID.randomUUID().toString())
            .name("agent-reply")
            .parts(replyParts(reply, surface))
            .build()

    fun text(parts: List<Part<*>>): String =
        parts.filterIsInstance<TextPart>().joinToString("\n") { it.text() }

    /**
     * The reply of an agent in a task: the latest status message while the task waits
     * for input, the last artifact once it completed.
     */
    fun readReply(task: Task): AgentReply = readReply(replyParts(task))

    /** The A2UI messages of the reply in a task, empty if the agent sent no surface. */
    fun readSurface(task: Task): List<Map<String, Any?>> = A2ui.messages(replyParts(task))

    private fun replyParts(task: Task): List<Part<*>> =
        when (task.status().state()) {
            TaskState.TASK_STATE_INPUT_REQUIRED -> task.status().message()?.parts()
            TaskState.TASK_STATE_COMPLETED -> task.artifacts()?.lastOrNull()?.parts()
            else -> null
        } ?: throw IllegalStateException("Task ${task.id()} has no reply in state ${task.status().state()}")

    /** The [AgentReply] in the data part of a reply. */
    fun readReply(parts: List<Part<*>>): AgentReply {
        val data = parts.filterIsInstance<DataPart>().lastOrNull { it.metadata() == AGENT_REPLY_METADATA }
            ?: throw IllegalStateException("The reply has no agent reply data")
        return objectMapper.convertValue(data.data(), AgentReply::class.java)
    }
}
