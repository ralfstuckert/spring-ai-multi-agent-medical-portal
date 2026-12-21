package com.rst.multiagent.orchestrator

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

    fun step(conversationId: String?, userMessage: String, channel: ConversationChannel): ConversationStepResult {
        val existing = when (conversationId) {
            null -> createConversation()
            else -> conversationRepository.findById(conversationId)
                ?: throw IllegalArgumentException("Conversation $conversationId does not exist")
        }
        val activeConversationId = existing.conversationId

        if (existing.status == ConversationStatus.CANCELLED) {
            return ConversationStepResult(
                conversationId = activeConversationId,
                status = ConversationStatus.CANCELLED,
                route = existing.route,
                workflowPhase = WorkflowPhase.CANCELLED,
                assistantMessage = "Diese Unterhaltung wurde bereits abgebrochen.",
                knownFacts = existing.knownFacts,
            )
        }

        val userAppended = existing.copy(
            messages = existing.messages + ConversationMessage(MessageRole.USER, userMessage),
        )
        val availableAgents = a2aAgentClient.availableAgents()
        val decision = agentRouter.decide(userAppended, availableAgents)

        val finalSnapshot = when (decision.action) {
            RoutingAction.ASK_CLARIFICATION -> userAppended.copy(
                route = existing.route,
                // Keeps the waiting task, so that the agent can continue its dialog
                workflowState = WorkflowState(phase = WorkflowPhase.ROUTING, context = existing.workflowState.context),
                messages = userAppended.messages + ConversationMessage(
                    MessageRole.ASSISTANT,
                    decision.assistantMessage.orEmpty(),
                ),
            )
            RoutingAction.DELEGATE -> {
                val agentName = decision.targetAgentName
                    ?: throw IllegalStateException("Routing decision DELEGATE is missing targetAgentName")
                val waitingTask = existing.workflowState.context[WAITING_TASK_KEY]
                    ?.takeIf { existing.route == agentName }
                val (agentReply, waitingTaskId) = a2aAgentClient.send(
                    agentName = agentName,
                    conversationId = activeConversationId,
                    message = userMessage,
                    taskId = waitingTask,
                )
                val context = agentReply.workflowState.context - WAITING_TASK_KEY +
                    listOfNotNull(waitingTaskId?.let { WAITING_TASK_KEY to it })
                userAppended.copy(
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
            }
        }

        conversationRepository.save(finalSnapshot)
        eventBus.publish(finalSnapshot)

        return ConversationStepResult(
            conversationId = activeConversationId,
            status = finalSnapshot.status,
            route = finalSnapshot.route,
            workflowPhase = finalSnapshot.workflowState.phase,
            assistantMessage = finalSnapshot.messages.lastOrNull { it.role == MessageRole.ASSISTANT }?.text.orEmpty(),
            knownFacts = finalSnapshot.knownFacts,
        )
    }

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
