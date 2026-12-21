package com.rst.multiagent.specialist

import com.rst.multiagent.shared.A2ui
import com.rst.multiagent.shared.AppointmentActions
import org.a2aproject.sdk.server.agentexecution.AgentExecutor
import org.a2aproject.sdk.server.agentexecution.RequestContext
import org.a2aproject.sdk.server.tasks.AgentEmitter
import org.a2aproject.sdk.spec.DataPart
import org.a2aproject.sdk.spec.Message
import org.a2aproject.sdk.spec.MessageSendParams
import org.a2aproject.sdk.spec.Part
import org.a2aproject.sdk.spec.TextPart

/**
 * Sits in front of the executor of Spring AI Agent, which hands only the parts of a
 * message to the graph. It turns what the graph needs from the rest into parts: a click
 * on an A2UI surface becomes the equivalent text, and an announced A2UI renderer becomes
 * a marker part, so the graph adds a surface to its reply.
 */
class A2uiAgentExecutor(private val delegate: AgentExecutor) : AgentExecutor {

    override fun execute(context: RequestContext, emitter: AgentEmitter) {
        delegate.execute(translate(context), emitter)
    }

    override fun cancel(context: RequestContext, emitter: AgentEmitter) {
        delegate.cancel(context, emitter)
    }

    private fun translate(context: RequestContext): RequestContext {
        val message = context.message ?: return context
        val announced = A2ui.announced(message)
        val clicked = message.parts().any { A2ui.action(it) != null }
        if (!announced && !clicked) return context
        if (announced) context.callContext?.activateExtension(A2ui.EXTENSION_URI)

        val parts = message.parts().map { part -> A2ui.action(part)?.let { TextPart(AppointmentActions.text(it), null) } ?: part } +
            listOfNotNull(if (announced) SURFACE_REQUESTED else null)
        return RequestContext.Builder()
            .setParams(MessageSendParams(Message.builder(message).parts(parts).build(), context.configuration, context.metadata))
            .setTaskId(context.taskId)
            .setContextId(context.contextId)
            .setTask(context.task)
            .setRelatedTasks(context.relatedTasks)
            .setServerCallContext(context.callContext)
            .setTenant(context.tenant)
            .build()
    }

    companion object {
        /** Marks the parts of a message whose sender renders A2UI surfaces. */
        val SURFACE_REQUESTED: Part<*> = DataPart(mapOf("surface" to true), mapOf("kind" to "a2ui-requested"))

        fun surfaceRequested(parts: List<Part<*>>): Boolean =
            parts.any { it is DataPart && it.metadata()?.get("kind") == "a2ui-requested" }
    }
}
