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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.datasource.DriverManagerDataSource

/**
 * Changes of a conversation while another request of it is still running. The fakes run the
 * other request in the middle of their call, so that the order is fixed without threads.
 */
class ConversationConflictTest {

    private val dataSource = DriverManagerDataSource("jdbc:h2:mem:conflicts;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "").also {
        Flyway.configure().dataSource(it).schemas("orchestrator").defaultSchema("orchestrator").load().migrate()
    }
    private val repository = JdbcConversationRepository(JdbcClient.create(dataSource))
    private val agent = FakeAgent()
    private val router = FakeRouter()
    private val service = ConversationOrchestratorService(router, agent, ConversationEventBus(), repository)

    @Test
    fun `keeps a cancellation while the agent answers a message`() {
        val id = service.createConversation().conversationId
        agent.meanwhile = { service.cancelConversation(id) }

        val result = say(id, "Termine")

        assertEquals(ConversationStatus.CANCELLED, result.status)
        assertEquals(ConversationStatus.CANCELLED, service.getConversation(id).status)
    }

    @Test
    fun `keeps a cancellation while the agent answers a click`() {
        val id = service.createConversation().conversationId
        say(id, "Termine")
        agent.meanwhile = { service.cancelConversation(id) }

        val outcome = service.click(id, A2ui.Action("select_option", mapOf("optionId" to "X-1")), "surface")

        assertEquals(ConversationStatus.CANCELLED, outcome.result.status)
        assertEquals(ConversationStatus.CANCELLED, service.getConversation(id).status)
    }

    @Test
    fun `keeps a cancellation while the orchestrator asks back`() {
        val id = service.createConversation().conversationId
        router.meanwhile = { service.cancelConversation(id) }

        assertEquals(ConversationStatus.CANCELLED, say(id, "hm").status)
        assertEquals(ConversationStatus.CANCELLED, service.getConversation(id).status)
    }

    @Test
    fun `shows a booking the agent made during a cancellation`() {
        val id = service.createConversation().conversationId
        agent.meanwhile = { service.cancelConversation(id) }

        val result = say(id, "ja")

        assertEquals(ConversationStatus.COMPLETED, result.status)
        val stored = service.getConversation(id)
        assertEquals(ConversationStatus.COMPLETED, stored.status)
        assertEquals(WorkflowPhase.BOOKED, stored.workflowState.phase)
        assertEquals(listOf("Conversation cancelled by user request.", "ja", "Antwort auf ja"), texts(id))
        assertEquals(listOf(mapOf("surface" to "ja")), repository.findSurface(id))
        // The conflict does not book again
        assertEquals(listOf("ja"), agent.calls)
    }

    @Test
    fun `keeps both of two messages at once`() {
        val id = service.createConversation().conversationId
        agent.meanwhile = { say(id, "zweite") }

        say(id, "erste")

        assertEquals(listOf("zweite", "Antwort auf zweite", "erste", "Antwort auf erste"), texts(id))
        assertEquals(listOf("erste", "zweite"), agent.calls)
        assertEquals("task-erste", service.getConversation(id).workflowState.context["a2aTaskId"])
        assertEquals(listOf(mapOf("surface" to "erste")), repository.findSurface(id))
    }

    @Test
    fun `keeps a booking that overtakes another message`() {
        val id = service.createConversation().conversationId
        agent.meanwhile = { say(id, "ja") }

        val outcome = service.respond(id, "Termine", ConversationChannel.MCP, ui = true)

        assertEquals(ConversationStatus.COMPLETED, outcome.result.status)
        assertEquals("Antwort auf Termine", outcome.result.assistantMessage)
        assertEquals(listOf(mapOf("surface" to "ja")), outcome.surface)
        assertEquals(WorkflowPhase.BOOKED, service.getConversation(id).workflowState.phase)
        assertEquals(listOf("ja", "Antwort auf ja", "Termine", "Antwort auf Termine"), texts(id))
    }

    @Test
    fun `gives the kept surface only to a client that renders it`() {
        val id = service.createConversation().conversationId
        agent.meanwhile = { say(id, "ja") }

        assertEquals(emptyList<Any>(), service.respond(id, "Termine", ConversationChannel.MCP, ui = false).surface)
    }

    @Test
    fun `keeps the dialog of the agent when the orchestrator asks back meanwhile`() {
        val id = service.createConversation().conversationId
        router.meanwhile = { say(id, "Termine") }

        val result = say(id, "hm")

        assertEquals("Worum geht es?", result.assistantMessage)
        assertEquals(WorkflowPhase.SEARCH_RESULTS_READY, result.workflowPhase)
        assertEquals("task-Termine", service.getConversation(id).workflowState.context["a2aTaskId"])
        assertEquals(listOf("Termine", "Antwort auf Termine", "hm", "Worum geht es?"), texts(id))
    }

    @Test
    fun `cancels the newer state`() {
        val id = service.createConversation().conversationId
        val other = InterruptedRepository(repository) { say(id, "Termine") }

        val cancelled = ConversationOrchestratorService(router, agent, ConversationEventBus(), other).cancelConversation(id)

        assertEquals(ConversationStatus.CANCELLED, cancelled.status)
        assertEquals(cancelled.messages.map { it.text }, texts(id))
        assertEquals(listOf("Termine", "Antwort auf Termine", "Conversation cancelled by user request."), texts(id))
    }

    @Test
    fun `gives up after five conflicts`() {
        val id = service.createConversation().conversationId
        var attempts = 0
        val busy = object : ConversationRepository by repository {
            override fun update(snapshot: ConversationSnapshot, version: Long, surface: List<Map<String, Any?>>?) =
                false.also { attempts++ }
        }

        assertThrows(IllegalStateException::class.java) {
            ConversationOrchestratorService(router, agent, ConversationEventBus(), busy).step(id, "Termine", ConversationChannel.REST)
        }
        assertEquals(5, attempts)
        assertEquals(listOf("Termine"), agent.calls)
    }

    @Test
    fun `saves only the version that was read`() {
        val created = repository.create(ConversationSnapshot(conversationId = "version"))
        assertEquals(created, repository.load("version"))
        val changed = created.snapshot.copy(route = "dentist", workflowState = WorkflowState(route = "dentist"))
        val surface = listOf(mapOf("surface" to "a"))

        assertTrue(repository.update(changed, created.version, surface))
        assertEquals(StoredConversation(changed, 1), repository.load("version"))
        assertFalse(repository.update(created.snapshot, created.version, emptyList()))
        assertEquals(StoredConversation(changed, 1), repository.load("version"))
        assertEquals(surface, repository.findSurface("version"))
        // Without a new surface the last one stays
        assertTrue(repository.update(changed, 1))
        assertEquals(surface, repository.findSurface("version"))
        assertFalse(repository.update(changed.copy(conversationId = "unknown"), 0))
    }

    /** Runs [meanwhile] once, between the reading and the first change. */
    private class InterruptedRepository(
        private val repository: ConversationRepository,
        private var meanwhile: (() -> Unit)?,
    ) : ConversationRepository by repository {
        override fun update(snapshot: ConversationSnapshot, version: Long, surface: List<Map<String, Any?>>?): Boolean {
            meanwhile.also { meanwhile = null }?.invoke()
            return repository.update(snapshot, version, surface)
        }
    }

    private fun say(id: String, text: String) = service.step(id, text, ConversationChannel.REST)

    private fun texts(id: String) = service.getConversation(id).messages.map { it.text }

    /** Runs [meanwhile] once, during the next call. */
    private abstract class Interruptible {
        var meanwhile: (() -> Unit)? = null

        protected fun interrupt() = meanwhile.also { meanwhile = null }?.invoke()
    }

    /** Asks back on "hm" and passes everything else to the agent. */
    private class FakeRouter : Interruptible(), ConversationAgentRouter {
        override fun decide(
            snapshot: ConversationSnapshot,
            availableAgents: List<AgentCard>,
        ): AgentRoutingDecision {
            val message = snapshot.messages.last().text
            interrupt()
            return if (message == "hm") {
                AgentRoutingDecision(RoutingAction.ASK_CLARIFICATION, assistantMessage = "Worum geht es?")
            } else {
                AgentRoutingDecision(RoutingAction.DELEGATE, targetAgentName = "dentist")
            }
        }
    }

    /** Books on "ja"; every other answer waits for the next message. */
    private class FakeAgent : Interruptible(), A2aAgentClient {
        val calls = mutableListOf<String>()

        override fun availableAgents(): List<AgentCard> = listOf(
            AgentCard.builder().name("dentist").description("Dental care").version("1")
                .capabilities(AgentCapabilities.builder().build())
                .defaultInputModes(listOf("text/plain")).defaultOutputModes(listOf("text/plain")).skills(emptyList())
                .supportedInterfaces(listOf(AgentInterface("HTTP+JSON", "http://dentist.test/", null, "1.0"))).build(),
        )

        override fun send(agentName: String, conversationId: String, message: String, taskId: String?, ui: Boolean) = answer(message)

        override fun sendAction(agentName: String, conversationId: String, action: A2ui.Action, surfaceId: String, taskId: String?) =
            answer(action.name)

        private fun answer(message: String): AgentTaskReply {
            calls += message
            interrupt()
            val booked = message == "ja"
            return AgentTaskReply(
                reply = AgentReply(
                    assistantMessage = "Antwort auf $message",
                    workflowState = WorkflowState(
                        route = "dentist",
                        phase = if (booked) WorkflowPhase.BOOKED else WorkflowPhase.SEARCH_RESULTS_READY,
                    ),
                ),
                waitingTaskId = if (booked) null else "task-$message",
                surface = listOf(mapOf("surface" to message)),
            )
        }
    }
}
