package com.rst.multiagent.medical

import com.fasterxml.jackson.databind.ObjectMapper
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

interface OphthalmologistCatalogClient {
    val providerId: String
    val providerName: String
    fun search(request: AppointmentSearchRequest): SearchResponse
    fun book(optionId: String): BookingConfirmation
}

@Component
class McpOphthalmologistProviderAClient(
    properties: OphthalmologistAgentProperties,
) : OphthalmologistCatalogClient {
    override val providerId: String = "ophthalmologist-provider-a"
    override val providerName: String = "Augenzentrum Nord"

    private val objectMapper = jacksonObjectMapper()
    private val mcpClientDelegate = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        createMcpClient(
            endpoint = properties.providerAMcpUrl,
            clientName = "$providerId-client",
            clientTitle = "$providerName MCP Client",
        )
    }

    private val mcpClient: McpSyncClient
        get() = mcpClientDelegate.value

    override fun search(request: AppointmentSearchRequest): SearchResponse =
        callTool(
            mcpClient = mcpClient,
            objectMapper = objectMapper,
            toolName = "search_ophthalmologist_appointments",
            arguments = mapOf(
                "city" to request.city,
                "appointmentDate" to request.appointmentDate,
            ),
            responseType = SearchResponse::class.java,
        )

    override fun book(optionId: String): BookingConfirmation =
        callTool(
            mcpClient = mcpClient,
            objectMapper = objectMapper,
            toolName = "book_ophthalmologist_appointment",
            arguments = mapOf("optionId" to optionId),
            responseType = BookingConfirmation::class.java,
        )

    @PreDestroy
    fun close() {
        if (mcpClientDelegate.isInitialized()) {
            mcpClient.closeGracefully()
        }
    }
}

@Component
class McpOphthalmologistProviderBClient(
    properties: OphthalmologistAgentProperties,
) : OphthalmologistCatalogClient {
    override val providerId: String = "ophthalmologist-provider-b"
    override val providerName: String = "Augenzentrum Süd"

    private val objectMapper = jacksonObjectMapper()
    private val mcpClientDelegate = lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        createMcpClient(
            endpoint = properties.providerBMcpUrl,
            clientName = "$providerId-client",
            clientTitle = "$providerName MCP Client",
        )
    }

    private val mcpClient: McpSyncClient
        get() = mcpClientDelegate.value

    override fun search(request: AppointmentSearchRequest): SearchResponse =
        callTool(
            mcpClient = mcpClient,
            objectMapper = objectMapper,
            toolName = "search_ophthalmologist_appointments",
            arguments = mapOf(
                "city" to request.city,
                "appointmentDate" to request.appointmentDate,
            ),
            responseType = SearchResponse::class.java,
        )

    override fun book(optionId: String): BookingConfirmation =
        callTool(
            mcpClient = mcpClient,
            objectMapper = objectMapper,
            toolName = "book_ophthalmologist_appointment",
            arguments = mapOf("optionId" to optionId),
            responseType = BookingConfirmation::class.java,
        )

    @PreDestroy
    fun close() {
        if (mcpClientDelegate.isInitialized()) {
            mcpClient.closeGracefully()
        }
    }
}

private fun createMcpClient(
    endpoint: String,
    clientName: String,
    clientTitle: String,
): McpSyncClient {
    val transport = HttpClientStreamableHttpTransport.builder(endpoint)
        .connectTimeout(Duration.ofSeconds(10))
        .build()

    return runCatching {
        McpClient.sync(transport)
            .requestTimeout(Duration.ofSeconds(20))
            .initializationTimeout(Duration.ofSeconds(20))
            .clientInfo(McpSchema.Implementation(clientName, clientTitle, "0.1.0"))
            .build()
            .apply { initialize() }
    }.getOrElse { exception ->
        throw IllegalStateException("Unable to initialize MCP client for $endpoint", exception)
    }
}

private fun <T : Any> callTool(
    mcpClient: McpSyncClient,
    objectMapper: ObjectMapper,
    toolName: String,
    arguments: Map<String, Any>,
    responseType: Class<T>,
): T {
    val result = mcpClient.callTool(McpSchema.CallToolRequest(toolName, arguments))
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
