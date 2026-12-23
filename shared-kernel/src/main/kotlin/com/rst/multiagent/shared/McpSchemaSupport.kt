package com.rst.multiagent.shared

object McpSchemaSupport {

    fun bookingConfirmationSchema(): Map<String, Any> = objectSchema(
        properties = mapOf(
            "reference" to stringSchema(),
            "summary" to stringSchema(),
            "providerId" to stringSchema(),
            "providerName" to stringSchema(),
        ),
        required = listOf("reference", "summary", "providerId", "providerName"),
    )

    fun recommendationOptionSchema(): Map<String, Any> = objectSchema(
        properties = mapOf(
            "id" to stringSchema(),
            "title" to stringSchema(),
            "description" to stringSchema(),
            "start" to stringSchema(),
            "priceLabel" to stringSchema(),
            "providerId" to stringSchema(),
            "providerName" to stringSchema(),
            "specialty" to nullableStringSchema(),
            "practiceId" to stringSchema(),
            "address" to stringSchema(),
            "durationMinutes" to mapOf("type" to listOf("integer", "null")),
        ),
        required = listOf("id", "title", "description", "start", "priceLabel", "providerId", "providerName"),
    )

    fun searchResponseSchema(): Map<String, Any> = objectSchema(
        properties = mapOf(
            "options" to arraySchema(recommendationOptionSchema()),
        ),
        required = listOf("options"),
    )

    fun knownFactSchema(): Map<String, Any> = objectSchema(
        properties = mapOf(
            "key" to stringSchema(),
            "value" to stringSchema(),
        ),
        required = listOf("key", "value"),
    )

    fun workflowStateSchema(): Map<String, Any> = objectSchema(
        properties = mapOf(
            "route" to nullableStringSchema(),
            "phase" to stringSchema(WorkflowPhase.entries.map { it.name }),
            "context" to objectSchema(emptyMap(), additionalProperties = stringSchema()),
        ),
        required = listOf("phase", "context"),
    )

    fun conversationMessageSchema(): Map<String, Any> = objectSchema(
        properties = mapOf(
            "role" to stringSchema(MessageRole.entries.map { it.name }),
            "text" to stringSchema(),
            "timestamp" to mapOf("type" to "string", "format" to "date-time"),
        ),
        required = listOf("role", "text", "timestamp"),
    )

    fun conversationSnapshotSchema(): Map<String, Any> = objectSchema(
        properties = mapOf(
            "conversationId" to stringSchema(),
            "status" to stringSchema(ConversationStatus.entries.map { it.name }),
            "route" to nullableStringSchema(),
            "workflowState" to workflowStateSchema(),
            "knownFacts" to arraySchema(knownFactSchema()),
            "messages" to arraySchema(conversationMessageSchema()),
        ),
        required = listOf("conversationId", "status", "workflowState", "knownFacts", "messages"),
    )

    private fun stringSchema(enumValues: List<String>? = null): Map<String, Any> = buildMap {
        put("type", "string")
        enumValues?.let { put("enum", it) }
    }

    private fun nullableStringSchema(enumValues: List<String>? = null): Map<String, Any> = buildMap {
        put("type", listOf("string", "null"))
        enumValues?.let { values ->
            put("enum", buildList<Any?> {
                addAll(values)
                add(null)
            })
        }
    }

    private fun arraySchema(items: Map<String, Any>): Map<String, Any> = mapOf(
        "type" to "array",
        "items" to items,
    )

    private fun objectSchema(
        properties: Map<String, Any>,
        required: List<String> = emptyList(),
        additionalProperties: Any = false,
    ): Map<String, Any> = buildMap {
        put("type", "object")
        put("properties", properties)
        put("additionalProperties", additionalProperties)
        if (required.isNotEmpty()) {
            put("required", required)
        }
    }
}
