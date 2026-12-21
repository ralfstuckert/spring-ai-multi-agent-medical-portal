package com.rst.multiagent.providermock

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.rst.multiagent.shared.McpSchemaSupport
import io.modelcontextprotocol.server.McpServerFeatures
import io.modelcontextprotocol.server.McpSyncServerExchange
import io.modelcontextprotocol.spec.McpSchema
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class ProviderMcpToolConfiguration {
    private val objectMapper = jacksonObjectMapper()

    @Bean
    fun providerMcpTools(
        properties: ProviderProperties,
        catalog: ProviderCatalog,
    ): List<McpServerFeatures.SyncToolSpecification> {
        val specialty = properties.specialty
        val specialtyTitle = specialty.replaceFirstChar(Char::uppercase)

        return listOf(
            syncTool(
                name = "search_${specialty}_appointments",
                title = "Search $specialtyTitle Appointments",
                description = "Search deterministic $specialty appointments for provider ${properties.label}.",
                arguments = mapOf(
                    "city" to "City where the appointment should take place.",
                    "appointmentDate" to "Appointment date in YYYY-MM-DD format.",
                ),
                outputSchema = McpSchemaSupport.searchResponseSchema(),
                readOnly = true,
            ) { args -> catalog.search(args.required("city"), args.required("appointmentDate")) },
            syncTool(
                name = "book_${specialty}_appointment",
                title = "Book $specialtyTitle Appointment",
                description = "Book a previously selected $specialty appointment with provider ${properties.label}.",
                arguments = mapOf("optionId" to "$specialtyTitle appointment option id to reserve."),
                outputSchema = McpSchemaSupport.bookingConfirmationSchema(),
                readOnly = false,
            ) { args -> catalog.book(args.required("optionId")) },
        )
    }

    private fun syncTool(
        name: String,
        title: String,
        description: String,
        arguments: Map<String, String>,
        outputSchema: Map<String, Any>,
        readOnly: Boolean,
        handler: (Map<String, Any?>) -> Any,
    ): McpServerFeatures.SyncToolSpecification {
        val inputSchema = mapOf(
            "type" to "object",
            "properties" to arguments.mapValues { (_, text) -> mapOf("type" to "string", "description" to text) },
            "required" to arguments.keys.toList(),
            "additionalProperties" to false,
        )
        val annotations = McpSchema.ToolAnnotations.builder()
            .title(title)
            .readOnlyHint(readOnly)
            .destructiveHint(false)
            .idempotentHint(readOnly)
            .openWorldHint(false)
            .returnDirect(false)
            .build()

        return McpServerFeatures.SyncToolSpecification.builder()
            .tool(
                McpSchema.Tool.builder(name, inputSchema)
                    .title(title)
                    .description(description)
                    .outputSchema(outputSchema)
                    .annotations(annotations)
                    .build(),
            )
            .callHandler { _: McpSyncServerExchange, request: McpSchema.CallToolRequest ->
                runCatching { successResult(handler(request.arguments())) }.getOrElse(::errorResult)
            }
            .build()
    }

    private fun successResult(result: Any): McpSchema.CallToolResult {
        val json = objectMapper.writeValueAsString(result)
        return McpSchema.CallToolResult.builder()
            .addTextContent(json)
            .structuredContent(objectMapper.readValue(json, Any::class.java))
            .isError(false)
            .build()
    }

    private fun errorResult(exception: Throwable): McpSchema.CallToolResult =
        McpSchema.CallToolResult.builder()
            .addTextContent(exception.message ?: "Tool execution failed.")
            .isError(true)
            .build()

    private fun Map<String, Any?>.required(name: String): String =
        (this[name] as? String)?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Missing required argument '$name'.")
}
