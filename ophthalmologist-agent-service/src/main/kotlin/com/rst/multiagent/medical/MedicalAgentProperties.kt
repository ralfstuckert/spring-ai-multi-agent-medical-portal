package com.rst.multiagent.medical

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("app.ophthalmologist")
data class OphthalmologistAgentProperties(
    val agentName: String = "ophthalmologist-agent-service",
    val providerAMcpUrl: String = "http://localhost:8095/mcp",
    val providerBMcpUrl: String = "http://localhost:8096/mcp",
    val publicBaseUrl: String? = null,
)
