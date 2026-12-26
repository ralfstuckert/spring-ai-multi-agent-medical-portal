package com.rst.multiagent.shared

import com.google.protobuf.util.JsonFormat
import org.a2aproject.sdk.grpc.utils.ProtoUtils
import org.a2aproject.sdk.spec.AgentCard

/** Agent cards as JSON of A2A 1.0, by the mapping of the SDK: Jackson would not follow its schema. */
object AgentCardJson {
    fun write(card: AgentCard): String = JsonFormat.printer().print(ProtoUtils.ToProto.agentCard(card))

    /** Ignores unknown fields; absent lists come back empty, so the result need not equal the card written. */
    fun read(json: String): AgentCard {
        val card = org.a2aproject.sdk.grpc.AgentCard.newBuilder()
        JsonFormat.parser().ignoringUnknownFields().merge(json, card)
        return ProtoUtils.FromProto.agentCard(card)
    }
}
