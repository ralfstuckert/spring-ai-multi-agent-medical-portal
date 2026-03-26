package com.rst.multiagent.shared

import java.time.Instant

enum class ConversationChannel {
    REST,
    MCP,
}

enum class WorkflowPhase {
    ROUTING,
    COLLECTING_REQUIREMENTS,
    SEARCH_RESULTS_READY,
    AWAITING_CONFIRMATION,
    BOOKED,
    CANCELLED,
}

enum class ConversationStatus {
    ACTIVE,
    COMPLETED,
    CANCELLED,
}

enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM,
}

data class KnownFact(
    val key: String,
    val value: String,
)

data class WorkflowState(
    val route: String? = null,
    val phase: WorkflowPhase = WorkflowPhase.ROUTING,
    val context: Map<String, String> = emptyMap(),
)

data class ConversationMessage(
    val role: MessageRole,
    val text: String,
    val timestamp: Instant = Instant.now(),
)

data class ConversationSnapshot(
    val conversationId: String,
    val status: ConversationStatus = ConversationStatus.ACTIVE,
    val route: String? = null,
    val workflowState: WorkflowState = WorkflowState(),
    val knownFacts: List<KnownFact> = emptyList(),
    val messages: List<ConversationMessage> = emptyList(),
)

data class ConversationEvent(
    val type: String,
    val snapshot: ConversationSnapshot,
    val createdAt: Instant = Instant.now(),
)

data class ConversationStepRequest(
    val conversationId: String? = null,
    val userMessage: String,
)

data class ConversationStepResult(
    val conversationId: String,
    val status: ConversationStatus,
    val route: String?,
    val workflowPhase: WorkflowPhase,
    val assistantMessage: String,
    val knownFacts: List<KnownFact>,
)
