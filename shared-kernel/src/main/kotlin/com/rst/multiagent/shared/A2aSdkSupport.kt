package com.rst.multiagent.shared

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.google.protobuf.util.JsonFormat
import io.a2a.grpc.utils.ProtoUtils
import io.a2a.spec.AgentCapabilities
import io.a2a.spec.AgentCard
import io.a2a.spec.AgentSkill
import io.a2a.spec.DataPart
import io.a2a.spec.EventKind
import io.a2a.spec.Message
import io.a2a.spec.MessageSendParams
import io.a2a.spec.Part
import io.a2a.spec.Task
import io.a2a.spec.TaskState
import io.a2a.spec.TaskStatus
import io.a2a.spec.TextPart
import io.a2a.spec.TransportProtocol
import java.time.OffsetDateTime
import java.util.UUID

object A2aSdkSupport {

    private val objectMapper: ObjectMapper = ObjectMapper().findAndRegisterModules()
    private val grpcJsonPrinter: JsonFormat.Printer = JsonFormat.printer()

    fun standardAgentCard(
        name: String,
        description: String,
        url: String,
        skills: List<AgentSkill>,
        version: String = "0.1.0",
    ): AgentCard = AgentCard.Builder()
        .name(name)
        .description(description)
        .url(url)
        .version(version)
        .capabilities(
            AgentCapabilities.Builder()
                .streaming(false)
                .pushNotifications(false)
                .stateTransitionHistory(false)
                .extensions(emptyList())
                .build(),
        )
        .defaultInputModes(listOf(TEXT_MODE))
        .defaultOutputModes(listOf(TEXT_MODE))
        .skills(skills)
        .supportsAuthenticatedExtendedCard(false)
        .securitySchemes(emptyMap())
        .security(emptyList())
        .additionalInterfaces(emptyList())
        .preferredTransport(TransportProtocol.HTTP_JSON.asString())
        .protocolVersion("0.3.3")
        .signatures(emptyList())
        .build()

    fun standardSkill(
        id: String,
        name: String,
        description: String,
        examples: List<String> = emptyList(),
    ): AgentSkill = AgentSkill.Builder()
        .id(id)
        .name(name)
        .description(description)
        .tags(emptyList())
        .examples(examples)
        .inputModes(listOf(TEXT_MODE))
        .outputModes(listOf(TEXT_MODE))
        .security(emptyList())
        .build()

    fun toSdkMessage(envelope: A2AEnvelope): Message {
        val payload = buildMap<String, Any> {
            put("workflowState", objectMapper.convertValue(envelope.workflowState, MAP_TYPE))
            put("knownFacts", objectMapper.convertValue(envelope.knownFacts, LIST_OF_MAPS_TYPE))
            put("channel", envelope.channel.name)
        }

        return Message.Builder()
            .role(Message.Role.USER)
            .messageId(UUID.randomUUID().toString())
            .contextId(envelope.conversationId)
            .taskId(envelope.conversationId)
            .parts(
                TextPart(envelope.latestUserMessage),
                DataPart(payload),
            )
            .metadata(mapOf("conversationId" to envelope.conversationId))
            .extensions(emptyList())
            .referenceTaskIds(emptyList())
            .build()
    }

    fun toRestSendMessageRequestJson(envelope: A2AEnvelope): String =
        grpcJsonPrinter.print(
            ProtoUtils.ToProto.sendMessageRequest(
                MessageSendParams(toSdkMessage(envelope), null, emptyMap()),
            ),
        )

    fun parseRestSendMessageParams(json: String): MessageSendParams {
        val root = objectMapper.readTree(json)
        val messageNode = root["message"]
            ?: throw IllegalArgumentException("A2A REST request is missing top-level message.")

        val messageBuilder = Message.Builder()
            .role(parseRole(messageNode["role"]?.asText()))
            .messageId(messageNode["messageId"]?.asText() ?: UUID.randomUUID().toString())
            .parts(messageNode["content"]?.map(::restContentPart).orEmpty())
            .metadata(messageNode["metadata"]?.let { objectMapper.convertValue(it, MAP_TYPE) } ?: emptyMap())
            .extensions(messageNode["extensions"]?.let { objectMapper.convertValue(it, STRING_LIST_TYPE) } ?: emptyList())
            .referenceTaskIds(messageNode["referenceTaskIds"]?.let {
                objectMapper.convertValue(it, STRING_LIST_TYPE)
            } ?: emptyList())

        messageNode["contextId"]?.asText()?.takeIf(String::isNotBlank)?.let(messageBuilder::contextId)
        messageNode["taskId"]?.asText()?.takeIf(String::isNotBlank)?.let(messageBuilder::taskId)

        return MessageSendParams(
            messageBuilder.build(),
            null,
            root["metadata"]?.let { objectMapper.convertValue(it, MAP_TYPE) } ?: emptyMap(),
        )
    }

    fun toRestSendMessageResponseJson(event: EventKind): String =
        grpcJsonPrinter.print(ProtoUtils.ToProto.taskOrMessage(event))

    private fun parseRole(value: String?): Message.Role = when (value?.uppercase()) {
        "ROLE_AGENT", "AGENT" -> Message.Role.AGENT
        else -> Message.Role.USER
    }

    private fun restContentPart(node: JsonNode): Part<*> = when {
        node.has("text") -> TextPart(node["text"].asText())
        node.has("data") -> DataPart(
            objectMapper.convertValue(node["data"]["data"] ?: node["data"], MAP_TYPE),
        )

        else -> throw IllegalArgumentException("Unsupported A2A REST content part: $node")
    }

    fun toEnvelope(message: Message): A2AEnvelope {
        val payload = message.getParts()
            .filterIsInstance<DataPart>()
            .firstOrNull()
            ?.getData()
            .orEmpty()

        val conversationId = message.getContextId()
            ?: message.getTaskId()
            ?: payload["conversationId"]?.toString()
            ?: throw IllegalArgumentException("A2A message is missing contextId/taskId for conversation tracking.")

        val text = message.getParts()
            .filterIsInstance<TextPart>()
            .joinToString("\n") { it.getText() }
            .trim()

        return A2AEnvelope(
            conversationId = conversationId,
            latestUserMessage = text,
            workflowState = payload["workflowState"]?.let { objectMapper.convertValue(it, WorkflowState::class.java) }
                ?: WorkflowState(),
            knownFacts = payload["knownFacts"]?.let { objectMapper.convertValue(it, KNOWN_FACTS_TYPE) }
                ?: emptyList(),
            channel = payload["channel"]?.toString()?.let { ConversationChannel.valueOf(it) } ?: ConversationChannel.REST,
        )
    }

    fun toTask(requestMessage: Message, reply: AgentReply): Task {
        val assistantMessage = Message.Builder()
            .role(Message.Role.AGENT)
            .messageId(UUID.randomUUID().toString())
            .contextId(requestMessage.getContextId())
            .taskId(requestMessage.getTaskId())
            .parts(TextPart(reply.assistantMessage))
            .metadata(mapOf("workflowPhase" to reply.workflowState.phase.name))
            .extensions(emptyList())
            .referenceTaskIds(emptyList())
            .build()

        return Task.Builder()
            .id(requestMessage.getTaskId() ?: requestMessage.getContextId())
            .contextId(requestMessage.getContextId())
            .status(TaskStatus(toTaskState(reply.workflowState.phase), assistantMessage, OffsetDateTime.now()))
            .artifacts(emptyList())
            .history(listOf(assistantMessage))
            .metadata(replyMetadata(reply))
            .build()
    }

    fun toAgentReply(event: EventKind): AgentReply = when (event) {
        is Task -> fromTask(event)
        is Message -> AgentReply(
            assistantMessage = extractText(event),
            workflowState = WorkflowState(phase = WorkflowPhase.ROUTING),
        )

        else -> throw IllegalArgumentException("Unsupported A2A event type: ${event.javaClass.name}")
    }

    private fun fromTask(task: Task): AgentReply {
        val metadata = task.getMetadata().orEmpty()
        val workflowState = metadata["workflowState"]?.let { objectMapper.convertValue(it, WorkflowState::class.java) }
            ?: WorkflowState(phase = fromTaskState(task.getStatus().state()))
        val knownFacts = metadata["knownFacts"]?.let { objectMapper.convertValue(it, KNOWN_FACTS_TYPE) } ?: emptyList()
        val recommendations = metadata["recommendations"]?.let {
            objectMapper.convertValue(it, RECOMMENDATIONS_TYPE)
        } ?: emptyList()
        val booking = metadata["booking"]?.let { objectMapper.convertValue(it, BookingConfirmation::class.java) }
        val assistantMessage = task.getStatus().message()?.let(::extractText)
            ?: task.getHistory().orEmpty().lastOrNull()?.let(::extractText)
            ?: ""

        return AgentReply(
            assistantMessage = assistantMessage,
            workflowState = workflowState,
            knownFacts = knownFacts,
            recommendations = recommendations,
            booking = booking,
        )
    }

    private fun replyMetadata(reply: AgentReply): Map<String, Any> = buildMap {
        put("workflowState", objectMapper.convertValue(reply.workflowState, MAP_TYPE))
        put("knownFacts", objectMapper.convertValue(reply.knownFacts, LIST_OF_MAPS_TYPE))
        put("recommendations", objectMapper.convertValue(reply.recommendations, LIST_OF_MAPS_TYPE))
        reply.booking?.let { put("booking", objectMapper.convertValue(it, MAP_TYPE)) }
    }

    private fun extractText(message: Message): String =
        message.getParts()
            .mapNotNull(::extractPartText)
            .joinToString("\n")
            .trim()

    private fun extractPartText(part: Part<*>): String? = when (part) {
        is TextPart -> part.getText()
        else -> null
    }

    private fun toTaskState(phase: WorkflowPhase): TaskState = when (phase) {
        WorkflowPhase.ROUTING -> TaskState.WORKING
        WorkflowPhase.COLLECTING_REQUIREMENTS -> TaskState.INPUT_REQUIRED
        WorkflowPhase.SEARCH_RESULTS_READY -> TaskState.INPUT_REQUIRED
        WorkflowPhase.AWAITING_CONFIRMATION -> TaskState.INPUT_REQUIRED
        WorkflowPhase.BOOKED -> TaskState.COMPLETED
        WorkflowPhase.CANCELLED -> TaskState.CANCELED
    }

    private fun fromTaskState(state: TaskState): WorkflowPhase = when (state) {
        TaskState.SUBMITTED, TaskState.WORKING, TaskState.UNKNOWN -> WorkflowPhase.ROUTING
        TaskState.INPUT_REQUIRED -> WorkflowPhase.COLLECTING_REQUIREMENTS
        TaskState.COMPLETED -> WorkflowPhase.BOOKED
        TaskState.CANCELED -> WorkflowPhase.CANCELLED
        TaskState.AUTH_REQUIRED, TaskState.FAILED, TaskState.REJECTED -> WorkflowPhase.ROUTING
    }

    private const val TEXT_MODE = "text/plain"

    private val MAP_TYPE = object : TypeReference<Map<String, Any>>() {}
    private val LIST_OF_MAPS_TYPE = object : TypeReference<List<Map<String, Any>>>() {}
    private val KNOWN_FACTS_TYPE = object : TypeReference<List<KnownFact>>() {}
    private val RECOMMENDATIONS_TYPE = object : TypeReference<List<RecommendationOption>>() {}
    private val STRING_LIST_TYPE = object : TypeReference<List<String>>() {}
}
