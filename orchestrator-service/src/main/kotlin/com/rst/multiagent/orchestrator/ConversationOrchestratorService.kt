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

/** What a request adds to its conversation. */
private class ConversationUpdate(
    /** The message of the patient and the answer to it. */
    val messages: List<ConversationMessage>,
    /** The surface of the agent; null for a clarification, which keeps the last one. */
    val surface: List<Map<String, Any?>>?,
    /** Whether the client of the request renders A2UI. */
    val ui: Boolean,
    /** The state after the request, without its messages. */
    val state: (ConversationSnapshot) -> ConversationSnapshot,
)

@Service
class ConversationOrchestratorService(
    private val agentRouter: ConversationAgentRouter,
    private val a2aAgentClient: A2aAgentClient,
    private val eventBus: ConversationEventBus,
    private val conversationRepository: ConversationRepository,
) {

    fun createConversation(): ConversationSnapshot = start().snapshot

    private fun start(): StoredConversation {
        val stored = conversationRepository.create(
            ConversationSnapshot(
                conversationId = UUID.randomUUID().toString(),
                workflowState = WorkflowState(phase = WorkflowPhase.ROUTING),
            ),
        )
        eventBus.publish(stored.snapshot)
        return stored
    }

    fun step(conversationId: String?, userMessage: String, channel: ConversationChannel): ConversationStepResult =
        respond(conversationId, userMessage, channel, ui = false).result

    /**
     * Processes the patient message; with [ui] the client renders A2UI, so the agent is
     * asked for its surface.
     */
    fun respond(conversationId: String?, userMessage: String, channel: ConversationChannel, ui: Boolean): StepOutcome {
        val stored = conversationId?.let(::load) ?: start()
        val existing = stored.snapshot
        if (existing.status == ConversationStatus.CANCELLED) return StepOutcome(cancelledResult(existing))

        val message = ConversationMessage(MessageRole.USER, userMessage)
        val availableAgents = a2aAgentClient.availableAgents()
        val decision = if (availableAgents.isEmpty()) {
            AgentRoutingDecision(RoutingAction.ASK_CLARIFICATION, assistantMessage = NO_AGENTS)
        } else {
            agentRouter.decide(existing.copy(messages = existing.messages + message), availableAgents)
        }

        return when (decision.action) {
            RoutingAction.ASK_CLARIFICATION -> finish(
                stored,
                ConversationUpdate(
                    messages = listOf(message, ConversationMessage(MessageRole.ASSISTANT, decision.assistantMessage.orEmpty())),
                    surface = null,
                    ui = ui,
                ) { snapshot ->
                    // Keeps the waiting task, so that the agent can continue its dialog
                    snapshot.copy(workflowState = WorkflowState(phase = WorkflowPhase.ROUTING, context = snapshot.workflowState.context))
                },
            )
            RoutingAction.DELEGATE -> {
                val agentName = decision.targetAgentName
                    ?: throw IllegalStateException("Routing decision DELEGATE is missing targetAgentName")
                delegate(stored, message, agentName, ui) { waitingTask ->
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
        val stored = load(conversationId)
        val existing = stored.snapshot
        if (existing.status == ConversationStatus.CANCELLED) return StepOutcome(cancelledResult(existing))
        if (existing.status == ConversationStatus.COMPLETED) return currentState(existing)
        val agentName = existing.route
            ?: throw IllegalArgumentException("Conversation $conversationId has no assigned agent yet")

        val message = ConversationMessage(MessageRole.USER, AppointmentActions.text(action))
        return delegate(stored, message, agentName, ui = true) { waitingTask ->
            a2aAgentClient.sendAction(agentName, conversationId, action, surfaceId ?: "appointment-$waitingTask", waitingTask)
        }
    }

    /** The state of the conversation and its last surface, for a view that is loaded again; changes nothing. */
    fun view(conversationId: String): StepOutcome = currentState(getConversation(conversationId))

    private fun currentState(snapshot: ConversationSnapshot) =
        StepOutcome(stepResult(snapshot), conversationRepository.findSurface(snapshot.conversationId))

    private fun delegate(
        stored: StoredConversation,
        message: ConversationMessage,
        agentName: String,
        ui: Boolean,
        call: (waitingTask: String?) -> AgentTaskReply,
    ): StepOutcome {
        val waitingTask = stored.snapshot.workflowState.context[WAITING_TASK_KEY]
            ?.takeIf { stored.snapshot.route == agentName }
        val (agentReply, waitingTaskId, surface) = call(waitingTask)
        val context = agentReply.workflowState.context - WAITING_TASK_KEY +
            listOfNotNull(waitingTaskId?.let { WAITING_TASK_KEY to it })
        val route = agentReply.workflowState.route ?: agentName
        val update = ConversationUpdate(
            messages = listOf(message, ConversationMessage(MessageRole.ASSISTANT, agentReply.assistantMessage)),
            surface = surface,
            ui = ui,
        ) { snapshot ->
            snapshot.copy(
                status = if (agentReply.workflowState.phase == WorkflowPhase.BOOKED) {
                    ConversationStatus.COMPLETED
                } else {
                    ConversationStatus.ACTIVE
                },
                route = route,
                workflowState = agentReply.workflowState.copy(route = route, context = context),
                knownFacts = mergeFacts(agentReply.knownFacts),
            )
        }
        return finish(stored, update)
    }

    /**
     * Saves what a request adds to the conversation it has read as [stored]. If another
     * request has changed the conversation since, a booking always counts, as the
     * appointment exists; apart from that a cancellation drops the answer, and a booking or
     * the dialog of an agent stays when the answer has nothing newer to say.
     */
    private fun finish(stored: StoredConversation, update: ConversationUpdate): StepOutcome =
        saving(stored) { current, changed ->
            val existing = current.snapshot
            val next = update.state(existing)
            val booked = next.status == ConversationStatus.COMPLETED && update.surface != null
            if (changed && !booked && existing.status == ConversationStatus.CANCELLED) {
                return@saving StepOutcome(cancelledResult(existing))
            }
            val onlyMessages = changed && !booked &&
                (existing.status == ConversationStatus.COMPLETED || update.surface == null)
            val snapshot = (if (onlyMessages) existing else next).copy(messages = existing.messages + update.messages)
            if (!conversationRepository.update(snapshot, current.version, update.surface.takeUnless { onlyMessages })) {
                return@saving null
            }
            eventBus.publish(snapshot)
            when {
                !onlyMessages -> StepOutcome(stepResult(snapshot), update.surface.orEmpty())
                update.ui -> currentState(snapshot)
                else -> StepOutcome(stepResult(snapshot))
            }
        }

    /**
     * Runs [save] on [stored], and again on the newer state each time it returns null because
     * another request has changed the conversation.
     */
    private fun <T : Any> saving(stored: StoredConversation, save: (current: StoredConversation, changed: Boolean) -> T?): T {
        var current = stored
        repeat(MAX_SAVE_ATTEMPTS) { attempt ->
            save(current, attempt > 0)?.let { return it }
            current = load(stored.snapshot.conversationId)
        }
        throw IllegalStateException("Conversation ${stored.snapshot.conversationId} is changed by too many requests at once")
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

    fun getConversation(conversationId: String): ConversationSnapshot = load(conversationId).snapshot

    private fun load(conversationId: String): StoredConversation =
        conversationRepository.load(conversationId)
            ?: throw IllegalArgumentException("Conversation $conversationId does not exist")

    fun cancelConversation(conversationId: String): ConversationSnapshot =
        saving(load(conversationId)) { (existing, version), _ ->
            val cancelled = existing.copy(
                status = ConversationStatus.CANCELLED,
                workflowState = existing.workflowState.copy(phase = WorkflowPhase.CANCELLED),
                messages = existing.messages + ConversationMessage(
                    MessageRole.SYSTEM,
                    "Conversation cancelled by user request.",
                ),
            )
            cancelled.takeIf { conversationRepository.update(it, version) }?.also(eventBus::publish)
        }

    fun subscribe(conversationId: String) = eventBus.subscribe(conversationId, getConversation(conversationId))

    private fun mergeFacts(newFacts: List<KnownFact>): List<KnownFact> =
        newFacts.associateBy { it.key }.values.sortedBy { it.key }

    private companion object {
        /** The A2A task of the assigned agent that waits for the next message. */
        const val WAITING_TASK_KEY = "a2aTaskId"

        const val MAX_SAVE_ATTEMPTS = 5

        const val NO_AGENTS = "Im Moment kann ich hier leider nicht helfen. Bitte versuche es später noch einmal."
    }
}
