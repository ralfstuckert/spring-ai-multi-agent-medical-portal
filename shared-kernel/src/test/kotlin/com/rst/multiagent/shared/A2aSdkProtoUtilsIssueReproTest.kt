package com.rst.multiagent.shared

import com.google.protobuf.util.JsonFormat
import io.a2a.grpc.SendMessageRequest
import io.a2a.grpc.SendMessageResponse
import io.a2a.grpc.utils.ProtoUtils
import io.a2a.spec.InvalidRequestError
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.Test

class A2aSdkProtoUtilsIssueReproTest {

    private val grpcJsonParser: JsonFormat.Parser = JsonFormat.parser().ignoringUnknownFields()

    @Test
    fun `sdk from proto fails on nested data payload in standard request json`() {
        val json = A2aSdkSupport.toRestSendMessageRequestJson(
            A2AEnvelope(
                conversationId = "sdk-repro-request",
                latestUserMessage = "Morgen einen Flug nach Wien",
                workflowState = WorkflowState(phase = WorkflowPhase.ROUTING),
                knownFacts = emptyList(),
                channel = ConversationChannel.REST,
            ),
        )

        val builder = SendMessageRequest.newBuilder()
        grpcJsonParser.merge(json, builder)

        val exception = assertThrows<InvalidRequestError> {
            ProtoUtils.FromProto.messageSendParams(builder.build())
        }

        assertTrue(exception.message!!.contains("Request payload validation error"))
    }

    @Test
    fun `sdk from proto fails on nested metadata payload in standard response json`() {
        val requestMessage = A2aSdkSupport.toSdkMessage(
            A2AEnvelope(
                conversationId = "sdk-repro-response",
                latestUserMessage = "Brauche morgen Zahnarzt",
                workflowState = WorkflowState(phase = WorkflowPhase.ROUTING),
                knownFacts = emptyList(),
                channel = ConversationChannel.REST,
            ),
        )
        val task = A2aSdkSupport.toTask(
            requestMessage,
            AgentReply(
                assistantMessage = "Ich habe drei Termine gefunden.",
                workflowState = WorkflowState(phase = WorkflowPhase.SEARCH_RESULTS_READY),
            ),
        )

        val json = A2aSdkSupport.toRestSendMessageResponseJson(task)
        val builder = SendMessageResponse.newBuilder()
        grpcJsonParser.merge(json, builder)

        val exception = assertThrows<InvalidRequestError> {
            ProtoUtils.FromProto.task(builder.task)
        }

        assertTrue(exception.message!!.contains("Request payload validation error"))
    }
}
