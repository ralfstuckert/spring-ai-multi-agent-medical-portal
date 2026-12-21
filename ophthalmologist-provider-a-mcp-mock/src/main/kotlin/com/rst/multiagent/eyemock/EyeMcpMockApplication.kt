package com.rst.multiagent.eyemock

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.rst.multiagent.shared.BookingConfirmation
import com.rst.multiagent.shared.McpSchemaSupport
import com.rst.multiagent.shared.RecommendationOption
import com.rst.multiagent.shared.SearchResponse
import io.modelcontextprotocol.server.McpServerFeatures
import io.modelcontextprotocol.server.McpSyncServerExchange
import io.modelcontextprotocol.spec.McpSchema
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.stereotype.Component

@SpringBootApplication
class EyeMcpMockApplication

fun main(args: Array<String>) {
    runApplication<EyeMcpMockApplication>(*args)
}

@Component
class EyeCatalogToolService {
    private val providerId = "ophthalmologist-provider-a"
    private val providerName = "Augenzentrum Nord"

    fun search_ophthalmologist_appointments(city: String, appointmentDate: String): SearchResponse =
        SearchResponse(
            options = listOf(
                RecommendationOption(
                    id = "OPA-1",
                    title = "Augenzentrum $city",
                    description = "Sehtest und Vorsorgeuntersuchung",
                    start = "$appointmentDate 08:30",
                    priceLabel = "Kasse",
                    providerId = providerId,
                    providerName = providerName,
                    specialty = "ophthalmologist",
                ),
                RecommendationOption(
                    id = "OPA-2",
                    title = "Vision Care $city",
                    description = "Nachmittagstermin mit OCT-Option",
                    start = "$appointmentDate 14:20",
                    priceLabel = "Kasse/Privat",
                    providerId = providerId,
                    providerName = providerName,
                    specialty = "ophthalmologist",
                ),
            ),
        )

    fun book_ophthalmologist_appointment(optionId: String): BookingConfirmation = BookingConfirmation(
        reference = "OPH-PROV-A-$optionId",
        summary = "Augenarzttermin $optionId wurde bei $providerName reserviert.",
        providerId = providerId,
        providerName = providerName,
    )
}

@Configuration
class EyeMcpToolConfiguration {
    private val objectMapper = jacksonObjectMapper()

    @Bean
    fun eyeMcpTools(toolService: EyeCatalogToolService): List<McpServerFeatures.SyncToolSpecification> = listOf(
        syncTool(
            tool = tool(
                name = "search_ophthalmologist_appointments",
                title = "Search Ophthalmologist Appointments",
                description = "Search deterministic ophthalmologist appointments for provider A.",
                properties = mapOf(
                    "city" to stringProperty("City where the appointment should take place."),
                    "appointmentDate" to stringProperty("Appointment date in YYYY-MM-DD format."),
                ),
                required = listOf("city", "appointmentDate"),
                outputSchema = McpSchemaSupport.searchResponseSchema(),
                annotations = McpSchema.ToolAnnotations(
                    "Search Ophthalmologist Appointments",
                    true,
                    false,
                    true,
                    false,
                    false,
                ),
            ),
            objectMapper = objectMapper,
        ) { args ->
            toolService.search_ophthalmologist_appointments(
                city = requiredStringArg(args, "city"),
                appointmentDate = requiredStringArg(args, "appointmentDate"),
            )
        },
        syncTool(
            tool = tool(
                name = "book_ophthalmologist_appointment",
                title = "Book Ophthalmologist Appointment",
                description = "Book a previously selected ophthalmologist appointment with provider A.",
                properties = mapOf(
                    "optionId" to stringProperty("Ophthalmologist appointment option id to reserve."),
                ),
                required = listOf("optionId"),
                outputSchema = McpSchemaSupport.bookingConfirmationSchema(),
                annotations = McpSchema.ToolAnnotations(
                    "Book Ophthalmologist Appointment",
                    false,
                    false,
                    false,
                    false,
                    false,
                ),
            ),
            objectMapper = objectMapper,
        ) { args ->
            toolService.book_ophthalmologist_appointment(requiredStringArg(args, "optionId"))
        },
    )

    private fun syncTool(
        tool: McpSchema.Tool,
        objectMapper: ObjectMapper,
        handler: (Map<String, Any?>) -> Any,
    ): McpServerFeatures.SyncToolSpecification =
        McpServerFeatures.SyncToolSpecification.builder()
            .tool(tool)
            .callHandler { _: McpSyncServerExchange, request: McpSchema.CallToolRequest ->
                runCatching {
                    val result = handler(request.arguments())
                    callToolResult(objectMapper, result)
                }.getOrElse { exception ->
                    McpSchema.CallToolResult(
                        listOf(McpSchema.TextContent(exception.message ?: "Tool execution failed.")),
                        true,
                        null,
                        null,
                    )
                }
            }
            .build()

    private fun tool(
        name: String,
        title: String,
        description: String,
        properties: Map<String, Any>,
        required: List<String>,
        outputSchema: Map<String, Any>? = null,
        annotations: McpSchema.ToolAnnotations,
    ): McpSchema.Tool =
        McpSchema.Tool.builder()
            .name(name)
            .title(title)
            .description(description)
            .inputSchema(McpSchema.JsonSchema("object", properties, required, false, null, null))
            .apply { outputSchema?.let(::outputSchema) }
            .annotations(annotations)
            .build()

    private fun stringProperty(description: String): Map<String, Any> = mapOf(
        "type" to "string",
        "description" to description,
    )

    private fun requiredStringArg(arguments: Map<String, Any?>, name: String): String =
        (arguments[name] as? String)?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Missing required argument '$name'.")

    private fun callToolResult(objectMapper: ObjectMapper, result: Any): McpSchema.CallToolResult {
        val json = objectMapper.writeValueAsString(result)
        val structuredContent = objectMapper.readValue(json, Any::class.java)
        return McpSchema.CallToolResult(
            listOf(McpSchema.TextContent(json)),
            false,
            structuredContent,
            null,
        )
    }
}
