package com.rst.multiagent.specialist

import org.springframework.ai.agent.ResumeState
import org.springframework.ai.agent.RunIdentification
import org.springframework.ai.agent.checkpoint.CheckpointStore
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import tools.jackson.databind.json.JsonMapper

/**
 * Keeps the latest snapshot of each interrupted dialog run as JSON in
 * `<schema>.agent_checkpoints`, so that a dialog continues after a restart.
 */
@Repository
class JdbcCheckpointStore(
    properties: SpecialistAgentProperties,
    private val jdbcClient: JdbcClient,
) : CheckpointStore {

    // The schema name is validated in SpecialistAgentProperties, as it becomes part of the SQL.
    private val table = "${properties.databaseSchema}.agent_checkpoints"

    // Spring AI Agent serializes its snapshots with Jackson 3, unlike the rest of the project.
    private val jsonMapper = JsonMapper.builder().build()

    override fun save(runId: RunIdentification, snapshot: ResumeState) {
        val params = mapOf(
            "runId" to runId.runId(),
            "sessionId" to runId.sessionId(),
            "snapshot" to jsonMapper.writeValueAsString(snapshot),
        )
        val updated = jdbcClient.sql(
            """
            UPDATE $table
            SET session_id = :sessionId, snapshot = :snapshot, updated_at = CURRENT_TIMESTAMP
            WHERE run_id = :runId
            """.trimIndent(),
        ).params(params).update()

        if (updated == 0) {
            jdbcClient.sql(
                """
                INSERT INTO $table (run_id, session_id, snapshot, updated_at)
                VALUES (:runId, :sessionId, :snapshot, CURRENT_TIMESTAMP)
                """.trimIndent(),
            ).params(params).update()
        }
    }

    override fun getLatestSnapshot(runId: RunIdentification): ResumeState? =
        jdbcClient.sql("SELECT snapshot FROM $table WHERE run_id = :runId")
            .param("runId", runId.runId())
            .query(String::class.java)
            .optional()
            .map { jsonMapper.readValue(it, ResumeState::class.java) }
            .orElse(null)

    override fun delete(runId: RunIdentification) {
        jdbcClient.sql("DELETE FROM $table WHERE run_id = :runId")
            .param("runId", runId.runId())
            .update()
    }
}
