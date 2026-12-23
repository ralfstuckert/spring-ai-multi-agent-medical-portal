package com.rst.multiagent.orchestrator

import com.rst.multiagent.shared.A2ui
import com.rst.multiagent.shared.AppointmentActions
import com.rst.multiagent.shared.ConversationChannel
import com.rst.multiagent.shared.ConversationMessage
import com.rst.multiagent.shared.ConversationSnapshot
import com.rst.multiagent.shared.ConversationStatus
import com.rst.multiagent.shared.ConversationStepResult
import com.rst.multiagent.shared.KnownFact
import com.rst.multiagent.shared.MessageRole
import com.rst.multiagent.shared.WorkflowPhase
import com.rst.multiagent.shared.WorkflowState
import org.springframework.stereotype.Service
import java.util.UUID

/** The result of a step and, for a client that renders A2UI, the surface of the agent. */
data class StepOutcome(
    val result: ConversationStepResult,
    val surface: List<Map<String, Any?>> = emptyList(),
)

@Service
class ConversationOrchestratorService(
    private val agentRouter: ConversationAgentRouter,
    private val a2aAgentClient: A2aAgentClient,
    private val eventBus: ConversationEventBus,
    private val conversationRepository: ConversationRepository,
) {

    fun createConversation(): ConversationSnapshot {
        val snapshot = ConversationSnapshot(
            conversationId = UUID.randomUUID().toString(),
            workflowState = WorkflowState(phase = WorkflowPhase.ROUTING),
        )
        conversationRepository.save(snapshot)
        eventBus.publish(snapshot)
        return snapshot
    }

    fun step(conversationId: String?, userMessage: String, channel: ConversationChannel): ConversationStepResult =
        respond(conversationId, userMessage, channel, ui = false).result

    /**
     * Processes the patient message; with [ui] the client renders A2UI, so the agent is
     * asked for its surface.
     */
    fun respond(conversationId: String?, userMessage: String, channel: ConversationChannel, ui: Boolean): StepOutcome {
        val existing = when (conversationId) {
            null -> createConversation()
            else -> conversationRepository.findById(conversationId)
                ?: throw IllegalArgumentException("Conversation $conversationId does not exist")
        }
        if (existing.status == ConversationStatus.CANCELLED) return StepOutcome(cancelledResult(existing))

        val userAppended = existing.copy(
            messages = existing.messages + ConversationMessage(MessageRole.USER, userMessage),
        )
        val availableAgents = a2aAgentClient.availableAgents()
        val decision = agentRouter.decide(userAppended, availableAgents)

        return when (decision.action) {
            RoutingAction.ASK_CLARIFICATION -> StepOutcome(
                finish(
                    userAppended.copy(
                        route = existing.route,
                        // Keeps the waiting task, so that the agent can continue its dialog
                        workflowState = WorkflowState(phase = WorkflowPhase.ROUTING, context = existing.workflowState.context),
                        messages = userAppended.messages + ConversationMessage(
                            MessageRole.ASSISTANT,
                            decision.assistantMessage.orEmpty(),
                        ),
                    ),
                ),
            )
            RoutingAction.DELEGATE -> {
                val agentName = decision.targetAgentName
                    ?: throw IllegalStateException("Routing decision DELEGATE is missing targetAgentName")
                delegate(existing, userAppended, agentName) { waitingTask ->
                    a2aAgentClient.send(agentName, existing.conversationId, userMessage, waitingTask, ui)
                }
            }
        }
    }

    /**
     * Passes a click on the surface of the assigned agent to that agent, without routing;
     * the history shows the input the click stands for. After the booking a click changes
     * nothing: an outdated view gets the booking to show.
     */
    fun click(conversationId: String, action: A2ui.Action, surfaceId: String?): StepOutcome {
        val existing = getConversation(conversationId)
        if (existing.status == ConversationStatus.CANCELLED) return StepOutcome(cancelledResult(existing))
        if (existing.status == ConversationStatus.COMPLETED) return currentState(existing)
        val agentName = existing.route
            ?: throw IllegalArgumentException("Conversation $conversationId has no assigned agent yet")

        val userAppended = existing.copy(
            messages = existing.messages + ConversationMessage(MessageRole.USER, AppointmentActions.text(action)),
        )
        return delegate(existing, userAppended, agentName) { waitingTask ->
            a2aAgentClient.sendAction(agentName, conversationId, action, surfaceId ?: "appointment-$waitingTask", waitingTask)
        }
    }

    /** The state of the conversation and its last surface, for a view that is loaded again; changes nothing. */
    fun view(conversationId: String): StepOutcome = currentState(getConversation(conversationId))

    private fun currentState(snapshot: ConversationSnapshot) =
        StepOutcome(stepResult(snapshot), conversationRepository.findSurface(snapshot.conversationId))

    private fun delegate(
        existing: ConversationSnapshot,
        userAppended: ConversationSnapshot,
        agentName: String,
        call: (waitingTask: String?) -> AgentTaskReply,
    ): StepOutcome {
        val waitingTask = existing.workflowState.context[WAITING_TASK_KEY]
            ?.takeIf { existing.route == agentName }
        val (agentReply, waitingTaskId, surface) = call(waitingTask)
        val context = agentReply.workflowState.context - WAITING_TASK_KEY +
            listOfNotNull(waitingTaskId?.let { WAITING_TASK_KEY to it })
        val snapshot = userAppended.copy(
            status = if (agentReply.workflowState.phase == WorkflowPhase.BOOKED) {
                ConversationStatus.COMPLETED
            } else {
                ConversationStatus.ACTIVE
            },
            route = agentReply.workflowState.route ?: agentName,
            workflowState = agentReply.workflowState.copy(
                route = agentReply.workflowState.route ?: agentName,
                context = context,
            ),
            knownFacts = mergeFacts(agentReply.knownFacts),
            messages = userAppended.messages + ConversationMessage(
                MessageRole.ASSISTANT,
                agentReply.assistantMessage,
            ),
        )
        return StepOutcome(finish(snapshot, surface), surface)
    }

    /** Without an answer of an agent [surface] is null: the last surface still fits the waiting dialog. */
    private fun finish(snapshot: ConversationSnapshot, surface: List<Map<String, Any?>>? = null): ConversationStepResult {
        conversationRepository.save(snapshot, surface)
        eventBus.publish(snapshot)
        return stepResult(snapshot)
    }

    private fun stepResult(snapshot: ConversationSnapshot) = ConversationStepResult(
        conversationId = snapshot.conversationId,
        status = snapshot.status,
        route = snapshot.route,
        workflowPhase = snapshot.workflowState.phase,
        assistantMessage = snapshot.messages.lastOrNull { it.role == MessageRole.ASSISTANT }?.text.orEmpty(),
        knownFacts = snapshot.knownFacts,
    )

    private fun cancelledResult(existing: ConversationSnapshot) = ConversationStepResult(
        conversationId = existing.conversationId,
        status = ConversationStatus.CANCELLED,
        route = existing.route,
        workflowPhase = WorkflowPhase.CANCELLED,
        assistantMessage = "Diese Unterhaltung wurde bereits abgebrochen.",
        knownFacts = existing.knownFacts,
    )

    fun getConversation(conversationId: String): ConversationSnapshot =
        conversationRepository.findById(conversationId)
            ?: throw IllegalArgumentException("Conversation $conversationId does not exist")

    fun cancelConversation(conversationId: String): ConversationSnapshot {
        val existing = getConversation(conversationId)
        val cancelled = existing.copy(
            status = ConversationStatus.CANCELLED,
            workflowState = existing.workflowState.copy(phase = WorkflowPhase.CANCELLED),
            messages = existing.messages + ConversationMessage(
                MessageRole.SYSTEM,
                "Conversation cancelled by user request.",
            ),
        )
        conversationRepository.save(cancelled)
        eventBus.publish(cancelled)
        return cancelled
    }

    fun subscribe(conversationId: String) = eventBus.subscribe(conversationId, getConversation(conversationId))

    private fun mergeFacts(newFacts: List<KnownFact>): List<KnownFact> =
        newFacts.associateBy { it.key }.values.sortedBy { it.key }

    private companion object {
        /** The A2A task of the assigned agent that waits for the next message. */
        const val WAITING_TASK_KEY = "a2aTaskId"
    }
}
