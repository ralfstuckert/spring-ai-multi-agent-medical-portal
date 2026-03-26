package com.rst.multiagent.shared

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class A2aSdkSupportTest {

    @Test
    fun `round trips standard rest send message request`() {
        val envelope = A2AEnvelope(
            conversationId = "conv-1",
            latestUserMessage = "Morgen einen Flug nach Wien",
            workflowState = WorkflowState(phase = WorkflowPhase.ROUTING),
            knownFacts = emptyList(),
            channel = ConversationChannel.REST,
        )

        val json = A2aSdkSupport.toRestSendMessageRequestJson(envelope)
        val parsed = A2aSdkSupport.parseRestSendMessageParams(json)

        assertEquals("conv-1", parsed.message().getContextId())
        assertEquals("conv-1", parsed.message().getTaskId())
        assertTrue(json.contains("\"role\": \"ROLE_USER\""))
        assertTrue(json.contains("\"content\""))
    }

    @Test
    fun `round trips standard rest send message response`() {
        val requestMessage = A2aSdkSupport.toSdkMessage(
            A2AEnvelope(
                conversationId = "conv-2",
                latestUserMessage = "Brauche morgen Zahnarzt",
                workflowState = WorkflowState(phase = WorkflowPhase.ROUTING),
                knownFacts = emptyList(),
                channel = ConversationChannel.REST,
            ),
        )
        val task = A2aSdkSupport.toTask(
            requestMessage,
            AgentReply(
                assistantMessage = "Ich habe drei Termine gefunden.",
                workflowState = WorkflowState(phase = WorkflowPhase.SEARCH_RESULTS_READY),
            ),
        )

        val json = A2aSdkSupport.toRestSendMessageResponseJson(task)

        assertTrue(json.contains("\"task\""))
        assertTrue(json.contains("\"state\": \"TASK_STATE_INPUT_REQUIRED\""))
    }
}
