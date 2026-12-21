package com.rst.multiagent.dentistmock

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
class DentistMcpMockApplication

fun main(args: Array<String>) {
    runApplication<DentistMcpMockApplication>(*args)
}

@Component
class DentistCatalogToolService {
    private val providerId = "dentist-provider-a"
    private val providerName = "Praxisverbund Zahn Nord"

    fun search_dentist_appointments(city: String, appointmentDate: String): SearchResponse =
        SearchResponse(
            options = listOf(
                RecommendationOption(
                    id = "DPA-1",
                    title = "Praxis Mitte $city",
                    description = "Kontrolltermin mit kurzer Wartezeit",
                    start = "$appointmentDate 09:10",
                    priceLabel = "Kasse",
                    providerId = providerId,
                    providerName = providerName,
                    specialty = "dentist",
                ),
                RecommendationOption(
                    id = "DPA-2",
                    title = "Praxis Spreebogen $city",
                    description = "Nachmittagstermin mit digitalem Röntgen",
                    start = "$appointmentDate 13:40",
                    priceLabel = "Kasse/Privat",
                    providerId = providerId,
                    providerName = providerName,
                    specialty = "dentist",
                ),
            ),
        )

    fun book_dentist_appointment(optionId: String): BookingConfirmation = BookingConfirmation(
        reference = "DEN-PROV-A-$optionId",
        summary = "Zahnarzttermin $optionId wurde bei $providerName reserviert.",
        providerId = providerId,
        providerName = providerName,
    )
}

@Configuration
class DentistMcpToolConfiguration {
    private val objectMapper = jacksonObjectMapper()

    @Bean
    fun dentistMcpTools(toolService: DentistCatalogToolService): List<McpServerFeatures.SyncToolSpecification> = listOf(
        syncTool(
            tool = tool(
                name = "search_dentist_appointments",
                title = "Search Dentist Appointments",
                description = "Search deterministic dentist appointments for provider A.",
                properties = mapOf(
                    "city" to stringProperty("City where the appointment should take place."),
                    "appointmentDate" to stringProperty("Appointment date in YYYY-MM-DD format."),
                ),
                required = listOf("city", "appointmentDate"),
                outputSchema = McpSchemaSupport.searchResponseSchema(),
                annotations = McpSchema.ToolAnnotations(
                    "Search Dentist Appointments",
                    true,
                    false,
                    true,
                    false,
                    false,
                ),
            ),
            objectMapper = objectMapper,
        ) { args ->
            toolService.search_dentist_appointments(
                city = requiredStringArg(args, "city"),
                appointmentDate = requiredStringArg(args, "appointmentDate"),
            )
        },
        syncTool(
            tool = tool(
                name = "book_dentist_appointment",
                title = "Book Dentist Appointment",
                description = "Book a previously selected dentist appointment with provider A.",
                properties = mapOf(
                    "optionId" to stringProperty("Dentist appointment option id to reserve."),
                ),
                required = listOf("optionId"),
                outputSchema = McpSchemaSupport.bookingConfirmationSchema(),
                annotations = McpSchema.ToolAnnotations(
                    "Book Dentist Appointment",
                    false,
                    false,
                    false,
                    false,
                    false,
                ),
            ),
            objectMapper = objectMapper,
        ) { args ->
            toolService.book_dentist_appointment(requiredStringArg(args, "optionId"))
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
