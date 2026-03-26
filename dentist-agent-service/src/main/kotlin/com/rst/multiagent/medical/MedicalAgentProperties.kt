package com.rst.multiagent.medical

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("app.dentist")
data class DentistAgentProperties(
    val agentName: String = "dentist-agent-service",
    val providerAMcpUrl: String = "http://localhost:8093/mcp",
    val providerBMcpUrl: String = "http://localhost:8094/mcp",
    val publicBaseUrl: String? = null,
)
