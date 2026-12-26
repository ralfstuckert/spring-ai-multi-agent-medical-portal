package com.rst.multiagent.orchestrator

import com.rst.multiagent.shared.ConversationSnapshot
import com.rst.multiagent.shared.KnownFact
import org.a2aproject.sdk.spec.AgentCard
import org.springframework.ai.chat.client.ChatClient
import org.springframework.ai.chat.model.ChatModel
import org.springframework.ai.converter.BeanOutputConverter
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

enum class RoutingAction {
    ASK_CLARIFICATION,
    DELEGATE,
}

data class AgentRoutingDecision(
    val action: RoutingAction,
    val targetAgentName: String? = null,
    val assistantMessage: String? = null,
)

interface ConversationAgentRouter {
    fun decide(snapshot: ConversationSnapshot, availableAgents: List<AgentCard>): AgentRoutingDecision
}

class LlmConversationAgentRouter(
    chatModel: ChatModel,
) : ConversationAgentRouter {

    private val chatClient = ChatClient.create(chatModel)
    private val decisionConverter = BeanOutputConverter(AgentRoutingDecision::class.java)

    override fun decide(snapshot: ConversationSnapshot, availableAgents: List<AgentCard>): AgentRoutingDecision {
        require(availableAgents.isNotEmpty()) { "No business agents are available for orchestration." }

        val decision = requireNotNull(
            chatClient.prompt()
                .system(SYSTEM_PROMPT)
                .user(buildDecisionPrompt(snapshot, availableAgents))
                .call()
                .entity(decisionConverter),
        ) { "Model returned no orchestration decision." }

        return validate(decision, availableAgents.map { it.name }.toSet())
    }

    private fun buildDecisionPrompt(snapshot: ConversationSnapshot, availableAgents: List<AgentCard>): String =
        """
        Decide how the orchestrator should handle the latest customer turn.
        
        Available downstream business agents:
        ${availableAgents.renderAgentsForPrompt()}
        
        Current conversation state:
        - conversationId: ${snapshot.conversationId}
        - currentAssignedAgent: ${snapshot.route ?: "none"}
        - workflowPhase: ${snapshot.workflowState.phase}
        - knownFacts:
        ${snapshot.knownFacts.renderFactsForPrompt()}
        
        Transcript so far:
        ${snapshot.messages.renderMessagesForPrompt()}
        
        Reply with JSON only.
        ${decisionConverter.format}
        """.trimIndent()

    private fun validate(decision: AgentRoutingDecision, availableAgentNames: Set<String>): AgentRoutingDecision =
        when (decision.action) {
            RoutingAction.DELEGATE -> {
                val agentName = decision.targetAgentName?.takeIf { it in availableAgentNames }
                    ?: throw IllegalStateException("Model selected an unavailable agent: ${decision.targetAgentName}")
                AgentRoutingDecision(
                    action = RoutingAction.DELEGATE,
                    targetAgentName = agentName,
                )
            }

            RoutingAction.ASK_CLARIFICATION -> {
                val assistantMessage = decision.assistantMessage?.trim().orEmpty()
                require(assistantMessage.isNotEmpty()) { "Model returned ASK_CLARIFICATION without assistantMessage." }
                AgentRoutingDecision(
                    action = RoutingAction.ASK_CLARIFICATION,
                    assistantMessage = assistantMessage,
                )
            }
        }

    private fun List<AgentCard>.renderAgentsForPrompt(): String = joinToString(separator = "\n\n") { card ->
        buildString {
            append("- name: ").append(card.name()).append('\n')
            append("  description: ").append(card.description()).append('\n')
            append("  url: ").append(card.supportedInterfaces().firstOrNull()?.url()).append('\n')
            append("  skills:\n")
            if (card.skills().isEmpty()) {
                append("    - none declared")
            } else {
                append(card.skills().joinToString(separator = "\n") { skill ->
                    "    - ${skill.name()} (${skill.id()}): ${skill.description()}"
                })
            }
        }
    }

    private fun List<KnownFact>.renderFactsForPrompt(): String =
        if (isEmpty()) {
            "  - none"
        } else {
            joinToString(separator = "\n") { fact -> "  - ${fact.key}: ${fact.value}" }
        }

    private fun List<com.rst.multiagent.shared.ConversationMessage>.renderMessagesForPrompt(): String =
        if (isEmpty()) {
            "  - no prior messages"
        } else {
            joinToString(separator = "\n") { message ->
                "- ${message.role.name}: ${message.text}"
            }
        }

    private companion object {
        const val SYSTEM_PROMPT = """
You are the conversation orchestrator for a medical services portal.

Your job is to decide whether the latest customer turn should:
1. be delegated to exactly one available downstream business agent, or
2. be answered by you, because it is unclear which available agent is responsible or none of them is.

Rules:
- Use only the provided agent cards and their declared skills. Do not assume hidden business capabilities.
- If the conversation is already assigned to an agent and the latest turn plausibly continues that workflow, delegate to the same agent.
- If exactly one available agent clearly fits, delegate.
- If it is unclear what the user needs or which available agent fits, ask a short clarification question in German.
- If it is clear what the user needs, but no available agent offers it, use ASK_CLARIFICATION to say in German, in one or two sentences, that this is not possible at the moment and what the portal can help with, according to the agent cards. Never mention agents, routing or skills.
- If the user mixes multiple unrelated domains in one turn, ask a clarification question in German instead of guessing.
- Do not answer domain questions yourself. Either delegate or clarify.
- For DELEGATE, set targetAgentName to the exact agent card name and leave assistantMessage empty.
- For ASK_CLARIFICATION, provide assistantMessage and leave targetAgentName empty.
"""
    }
}

@Configuration
class ConversationAgentRouterConfiguration {

    @Bean
    @ConditionalOnMissingBean(ConversationAgentRouter::class)
    fun conversationAgentRouter(chatModel: ChatModel): ConversationAgentRouter = LlmConversationAgentRouter(chatModel)
}
