package com.rst.multiagent.orchestrator

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("app.orchestrator")
data class OrchestratorProperties(
    val agentBaseUrls: List<String> = listOf(
        "http://localhost:9081",
        "http://localhost:9082",
    ),
    val mcpAllowedOriginPatterns: List<String> = listOf(
        "https://chatgpt.com",
        "https://*.chatgpt.com",
        "https://chat.openai.com",
        "https://platform.openai.com",
        "https://*.openai.com",
        "http://localhost:*",
        "http://127.0.0.1:*",
    ),
)
