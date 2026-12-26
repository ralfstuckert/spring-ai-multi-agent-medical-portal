package com.rst.multiagent.orchestrator

import com.rst.multiagent.shared.A2ui
import com.rst.multiagent.shared.AgentReply
import com.rst.multiagent.shared.ConversationChannel
import com.rst.multiagent.shared.ConversationSnapshot
import com.rst.multiagent.shared.ConversationStatus
import com.rst.multiagent.shared.WorkflowPhase
import com.rst.multiagent.shared.WorkflowState
import org.a2aproject.sdk.spec.AgentCapabilities
import org.a2aproject.sdk.spec.AgentCard
import org.a2aproject.sdk.spec.AgentInterface
import org.flywaydb.core.Flyway
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.datasource.DriverManagerDataSource

/** A conversation while no agent is registered. */
class NoAgentsTest {

    private val dataSource = DriverManagerDataSource("jdbc:h2:mem:no-agents;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "").also {
        Flyway.configure().dataSource(it).schemas("orchestrator").defaultSchema("orchestrator").load().migrate()
    }
    private var registered = emptyList<AgentCard>()
    private var routed = 0
    private val tasks = mutableListOf<String?>()

    private val router = object : ConversationAgentRouter {
        override fun decide(snapshot: ConversationSnapshot, availableAgents: List<AgentCard>): AgentRoutingDecision {
            routed++
            return AgentRoutingDecision(RoutingAction.DELEGATE, targetAgentName = "dentist-agent-service")
        }
    }
    private val client = object : A2aAgentClient {
        override fun availableAgents() = registered

        override fun send(agentName: String, conversationId: String, message: String, taskId: String?, ui: Boolean): AgentTaskReply {
            tasks += taskId
            return AgentTaskReply(AgentReply("Antwort auf $message", WorkflowState(phase = WorkflowPhase.AWAITING_CONFIRMATION)), waitingTaskId = "task-1")
        }

        override fun sendAction(agentName: String, conversationId: String, action: A2ui.Action, surfaceId: String, taskId: String?) =
            error("No clicks here")
    }
    private val service = ConversationOrchestratorService(router, client, ConversationEventBus(), JdbcConversationRepository(JdbcClient.create(dataSource)))

    @Test
    fun `asks the patient to try again later and keeps the dialog`() {
        registered = listOf(
            AgentCard.builder().name("dentist-agent-service").description("Dental care").version("1")
                .capabilities(AgentCapabilities.builder().build())
                .defaultInputModes(listOf("text/plain")).defaultOutputModes(listOf("text/plain")).skills(emptyList())
                .supportedInterfaces(listOf(AgentInterface("HTTP+JSON", "http://dentist.test/", null, "1.0"))).build(),
        )
        val id = service.step(null, "Termine", ConversationChannel.REST).conversationId
        val agents = registered

        registered = emptyList()
        val answer = service.step(id, "ja", ConversationChannel.REST)

        assertEquals("Im Moment kann ich hier leider nicht helfen. Bitte versuche es später noch einmal.", answer.assistantMessage)
        assertEquals(ConversationStatus.ACTIVE, answer.status)
        assertEquals(1, routed, "Nobody asks the language model without agents")
        assertEquals(listOf("Termine", "Antwort auf Termine", "ja", answer.assistantMessage), service.getConversation(id).messages.map { it.text })

        registered = agents
        service.step(id, "ja", ConversationChannel.REST)
        assertEquals(listOf(null, "task-1"), tasks)
    }
}
