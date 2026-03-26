package com.rst.multiagent.orchestrator

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.rst.multiagent.shared.ConversationMessage
import com.rst.multiagent.shared.ConversationSnapshot
import com.rst.multiagent.shared.ConversationStatus
import com.rst.multiagent.shared.KnownFact
import com.rst.multiagent.shared.WorkflowPhase
import com.rst.multiagent.shared.WorkflowState
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet

interface ConversationRepository {
    fun save(snapshot: ConversationSnapshot): ConversationSnapshot
    fun findById(conversationId: String): ConversationSnapshot?
}

@Repository
class JdbcConversationRepository(
    private val jdbcClient: JdbcClient,
) : ConversationRepository {

    private val objectMapper = jacksonObjectMapper().registerModule(JavaTimeModule())

    override fun save(snapshot: ConversationSnapshot): ConversationSnapshot {
        val params = mapOf(
            "conversationId" to snapshot.conversationId,
            "status" to snapshot.status.name,
            "route" to snapshot.route,
            "workflowPhase" to snapshot.workflowState.phase.name,
            "workflowContext" to objectMapper.writeValueAsString(snapshot.workflowState.context),
            "knownFacts" to objectMapper.writeValueAsString(snapshot.knownFacts),
            "messages" to objectMapper.writeValueAsString(snapshot.messages),
        )

        val updated = jdbcClient.sql(
            """
            UPDATE orchestrator.conversations
            SET status = :status,
                route = :route,
                workflow_phase = :workflowPhase,
                workflow_context = :workflowContext,
                known_facts = :knownFacts,
                messages = :messages,
                updated_at = CURRENT_TIMESTAMP
            WHERE conversation_id = :conversationId
            """.trimIndent(),
        ).params(params).update()

        if (updated == 0) {
            jdbcClient.sql(
                """
                INSERT INTO orchestrator.conversations (
                    conversation_id,
                    status,
                    route,
                    workflow_phase,
                    workflow_context,
                    known_facts,
                    messages,
                    created_at,
                    updated_at
                ) VALUES (
                    :conversationId,
                    :status,
                    :route,
                    :workflowPhase,
                    :workflowContext,
                    :knownFacts,
                    :messages,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                )
                """.trimIndent(),
            ).params(params).update()
        }

        return snapshot
    }

    override fun findById(conversationId: String): ConversationSnapshot? =
        jdbcClient.sql(
            """
            SELECT conversation_id,
                   status,
                   route,
                   workflow_phase,
                   workflow_context,
                   known_facts,
                   messages
            FROM orchestrator.conversations
            WHERE conversation_id = :conversationId
            """.trimIndent(),
        )
            .param("conversationId", conversationId)
            .query { rs, _ -> mapRow(rs) }
            .optional()
            .orElse(null)

    private fun mapRow(rs: ResultSet): ConversationSnapshot = ConversationSnapshot(
        conversationId = rs.getString("conversation_id"),
        status = ConversationStatus.valueOf(rs.getString("status")),
        route = rs.getString("route"),
        workflowState = WorkflowState(
            route = rs.getString("route"),
            phase = WorkflowPhase.valueOf(rs.getString("workflow_phase")),
            context = objectMapper.readValue(rs.getString("workflow_context"), STRING_MAP_TYPE),
        ),
        knownFacts = objectMapper.readValue(rs.getString("known_facts"), KNOWN_FACTS_TYPE),
        messages = objectMapper.readValue(rs.getString("messages"), MESSAGES_TYPE),
    )

    private companion object {
        val STRING_MAP_TYPE = object : TypeReference<Map<String, String>>() {}
        val KNOWN_FACTS_TYPE = object : TypeReference<List<KnownFact>>() {}
        val MESSAGES_TYPE = object : TypeReference<List<ConversationMessage>>() {}
    }
}
