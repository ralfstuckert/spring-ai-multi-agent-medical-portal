package com.rst.multiagent.shared

data class A2AEnvelope(
    val conversationId: String,
    val latestUserMessage: String,
    val workflowState: WorkflowState = WorkflowState(),
    val knownFacts: List<KnownFact> = emptyList(),
    val channel: ConversationChannel = ConversationChannel.REST,
)

data class AgentReply(
    val assistantMessage: String,
    val workflowState: WorkflowState,
    val knownFacts: List<KnownFact> = emptyList(),
    val recommendations: List<RecommendationOption> = emptyList(),
    val booking: BookingConfirmation? = null,
)
