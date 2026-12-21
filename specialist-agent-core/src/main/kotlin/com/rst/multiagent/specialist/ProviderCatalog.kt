package com.rst.multiagent.specialist

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.rst.multiagent.shared.AppointmentSearchRequest
import com.rst.multiagent.shared.BookingConfirmation
import com.rst.multiagent.shared.SearchResponse
import io.modelcontextprotocol.client.McpClient
import io.modelcontextprotocol.client.McpSyncClient
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport
import io.modelcontextprotocol.spec.McpSchema
import jakarta.annotation.PreDestroy
import org.springframework.stereotype.Component
import java.time.Duration

interface ProviderCatalogClient {
    val providerId: String
    val providerName: String
    fun search(request: AppointmentSearchRequest): SearchResponse
    fun book(optionId: String): BookingConfirmation
}

interface ProviderCatalog {
    val clients: List<ProviderCatalogClient>
}

/** One MCP client for each provider in the configuration. */
@Component
class McpProviderCatalog(
    properties: SpecialistAgentProperties,
) : ProviderCatalog {

    private val mcpClients = properties.providers.map { McpProviderCatalogClient(it, properties.specialty) }

    override val clients: List<ProviderCatalogClient> = mcpClients

    @PreDestroy
    fun close() {
        mcpClients.forEach(McpProviderCatalogClient::close)
    }
}

/** Connects on first use, so that the agent starts even if a provider is not available yet. */
class McpProviderCatalogClient(
    private val provider: ProviderProperties,
    private val specialty: String,
) : ProviderCatalogClient {
    override val providerId: String = provider.id
    override val providerName: String = provider.name

    private val objectMapper = jacksonObjectMapper()
    private val mcpClientDelegate = lazy(LazyThreadSafetyMode.SYNCHRONIZED, ::connect)
    private val mcpClient: McpSyncClient by mcpClientDelegate

    override fun search(request: AppointmentSearchRequest): SearchResponse =
        callTool(
            toolName = "search_${specialty}_appointments",
            arguments = mapOf(
                "city" to request.city,
                "appointmentDate" to request.appointmentDate,
            ),
            responseType = SearchResponse::class.java,
        )

    override fun book(optionId: String): BookingConfirmation =
        callTool(
            toolName = "book_${specialty}_appointment",
            arguments = mapOf("optionId" to optionId),
            responseType = BookingConfirmation::class.java,
        )

    fun close() {
        if (mcpClientDelegate.isInitialized()) {
            mcpClient.closeGracefully()
        }
    }

    private fun connect(): McpSyncClient {
        val transport = HttpClientStreamableHttpTransport.builder(provider.mcpUrl)
            .connectTimeout(Duration.ofSeconds(10))
            .build()
        val clientInfo = McpSchema.Implementation.builder("$providerId-client", "0.1.0")
            .title("$providerName MCP Client")
            .build()

        return runCatching {
            McpClient.sync(transport)
                .requestTimeout(Duration.ofSeconds(20))
                .initializationTimeout(Duration.ofSeconds(20))
                .clientInfo(clientInfo)
                .build()
                .apply { initialize() }
        }.getOrElse { exception ->
            throw IllegalStateException("Unable to initialize MCP client for ${provider.mcpUrl}", exception)
        }
    }

    private fun <T : Any> callTool(toolName: String, arguments: Map<String, Any>, responseType: Class<T>): T {
        val result = mcpClient.callTool(McpSchema.CallToolRequest.builder(toolName).arguments(arguments).build())
        if (result.isError() == true) {
            throw IllegalStateException(firstTextContent(result) ?: "MCP tool $toolName failed.")
        }

        result.structuredContent()?.let { structuredContent ->
            return objectMapper.convertValue(structuredContent, responseType)
        }

        val json = firstTextContent(result)
            ?: throw IllegalStateException("MCP tool $toolName returned neither structured content nor text content.")

        return objectMapper.readValue(json, responseType)
    }

    private fun firstTextContent(result: McpSchema.CallToolResult): String? =
        result.content()
            .firstNotNullOfOrNull { content -> (content as? McpSchema.TextContent)?.text() }
}
