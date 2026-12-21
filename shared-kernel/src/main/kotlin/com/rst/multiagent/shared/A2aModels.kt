package com.rst.multiagent.shared

data class AgentReply(
    val assistantMessage: String,
    val workflowState: WorkflowState,
    val knownFacts: List<KnownFact> = emptyList(),
    val recommendations: List<RecommendationOption> = emptyList(),
    val booking: BookingConfirmation? = null,
)
