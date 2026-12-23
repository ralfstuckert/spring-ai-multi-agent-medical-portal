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

/**
 * A conversation as it was read, with the [version] a change of it names. The version stays
 * here, as the snapshot goes to REST clients and the model.
 */
data class StoredConversation(val snapshot: ConversationSnapshot, val version: Long)

interface ConversationRepository {
    fun create(snapshot: ConversationSnapshot): StoredConversation

    /**
     * Saves the conversation, if it still has the [version] it was read with; otherwise
     * someone else has changed it, nothing is saved and the result is `false`.
     * [surface] replaces the stored A2UI surface, null keeps it.
     */
    fun update(snapshot: ConversationSnapshot, version: Long, surface: List<Map<String, Any?>>? = null): Boolean

    fun load(conversationId: String): StoredConversation?

    fun findById(conversationId: String): ConversationSnapshot? = load(conversationId)?.snapshot

    /**
     * The last A2UI surface of the assigned agent, empty if there is none. Apart from the
     * snapshot, which goes to REST clients and the model.
     */
    fun findSurface(conversationId: String): List<Map<String, Any?>>
}

@Repository
class JdbcConversationRepository(
    private val jdbcClient: JdbcClient,
) : ConversationRepository {

    private val objectMapper = jacksonObjectMapper().registerModule(JavaTimeModule())

    override fun create(snapshot: ConversationSnapshot): StoredConversation {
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
                version,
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
                0,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """.trimIndent(),
        ).params(params(snapshot)).update()
        return StoredConversation(snapshot, version = 0)
    }

    override fun update(snapshot: ConversationSnapshot, version: Long, surface: List<Map<String, Any?>>?): Boolean =
        jdbcClient.sql(
            """
            UPDATE orchestrator.conversations
            SET status = :status,
                route = :route,
                workflow_phase = :workflowPhase,
                workflow_context = :workflowContext,
                known_facts = :knownFacts,
                messages = :messages,
                surface = COALESCE(CAST(:surface AS TEXT), surface),
                version = version + 1,
                updated_at = CURRENT_TIMESTAMP
            WHERE conversation_id = :conversationId AND version = :version
            """.trimIndent(),
        )
            .params(params(snapshot))
            .param("version", version)
            .param("surface", surface?.let(objectMapper::writeValueAsString))
            .update() == 1

    private fun params(snapshot: ConversationSnapshot): Map<String, Any?> = mapOf(
        "conversationId" to snapshot.conversationId,
        "status" to snapshot.status.name,
        "route" to snapshot.route,
        "workflowPhase" to snapshot.workflowState.phase.name,
        "workflowContext" to objectMapper.writeValueAsString(snapshot.workflowState.context),
        "knownFacts" to objectMapper.writeValueAsString(snapshot.knownFacts),
        "messages" to objectMapper.writeValueAsString(snapshot.messages),
    )

    override fun load(conversationId: String): StoredConversation? =
        jdbcClient.sql(
            """
            SELECT conversation_id,
                   status,
                   route,
                   workflow_phase,
                   workflow_context,
                   known_facts,
                   messages,
                   version
            FROM orchestrator.conversations
            WHERE conversation_id = :conversationId
            """.trimIndent(),
        )
            .param("conversationId", conversationId)
            .query { rs, _ -> StoredConversation(mapRow(rs), rs.getLong("version")) }
            .optional()
            .orElse(null)

    override fun findSurface(conversationId: String): List<Map<String, Any?>> =
        jdbcClient.sql("SELECT surface FROM orchestrator.conversations WHERE conversation_id = :conversationId AND surface IS NOT NULL")
            .param("conversationId", conversationId)
            .query { rs, _ -> objectMapper.readValue(rs.getString("surface"), SURFACE_TYPE) }
            .optional()
            .orElse(emptyList())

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
        val SURFACE_TYPE = object : TypeReference<List<Map<String, Any?>>>() {}
        val MESSAGES_TYPE = object : TypeReference<List<ConversationMessage>>() {}
    }
}
