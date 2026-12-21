package com.rst.multiagent.specialist

import org.a2aproject.sdk.jsonrpc.common.json.JsonUtil
import org.a2aproject.sdk.jsonrpc.common.wrappers.ListTasksResult
import org.a2aproject.sdk.server.ServerCallContext
import org.a2aproject.sdk.server.tasks.InMemoryTaskStore
import org.a2aproject.sdk.server.tasks.TaskStateProvider
import org.a2aproject.sdk.server.tasks.TaskStore
import org.a2aproject.sdk.spec.ListTasksParams
import org.a2aproject.sdk.spec.Task
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

/**
 * Keeps the A2A tasks of a specialist agent in `<schema>.a2a_tasks`, so that a task
 * waiting for input can be resumed after a restart.
 */
@Repository
class JdbcTaskStore(
    properties: SpecialistAgentProperties,
    private val jdbcClient: JdbcClient,
) : TaskStore, TaskStateProvider {

    // The schema name is validated in SpecialistAgentProperties, as it becomes part of the SQL.
    private val table = "${properties.databaseSchema}.a2a_tasks"

    override fun save(task: Task, isReplicated: Boolean) {
        val params = mapOf(
            "taskId" to task.id(),
            "contextId" to task.contextId(),
            "state" to task.status().state().name,
            "task" to JsonUtil.toJson(task),
        )
        val updated = jdbcClient.sql(
            """
            UPDATE $table
            SET context_id = :contextId, state = :state, task = :task, updated_at = CURRENT_TIMESTAMP
            WHERE task_id = :taskId
            """.trimIndent(),
        ).params(params).update()

        if (updated == 0) {
            jdbcClient.sql(
                """
                INSERT INTO $table (task_id, context_id, state, task, updated_at)
                VALUES (:taskId, :contextId, :state, :task, CURRENT_TIMESTAMP)
                """.trimIndent(),
            ).params(params).update()
        }
    }

    override fun get(taskId: String): Task? =
        jdbcClient.sql("SELECT task FROM $table WHERE task_id = :taskId")
            .param("taskId", taskId)
            .query(String::class.java)
            .optional()
            .map { JsonUtil.fromJson(it, Task::class.java) }
            .orElse(null)

    override fun delete(taskId: String) {
        jdbcClient.sql("DELETE FROM $table WHERE task_id = :taskId")
            .param("taskId", taskId)
            .update()
    }

    /**
     * Filtering, ordering and paging are left to the SDK's in-memory store, given the
     * tasks of the requested context, so that they behave exactly as specified there.
     */
    override fun list(params: ListTasksParams, context: ServerCallContext?): ListTasksResult {
        val candidates = InMemoryTaskStore()
        val contextId = params.contextId()
        val query = if (contextId == null) {
            jdbcClient.sql("SELECT task FROM $table")
        } else {
            jdbcClient.sql("SELECT task FROM $table WHERE context_id = :contextId").param("contextId", contextId)
        }
        query.query(String::class.java).list().filterNotNull()
            .forEach { candidates.save(JsonUtil.fromJson(it, Task::class.java), false) }
        return candidates.list(params, context)
    }

    override fun isTaskActive(taskId: String): Boolean = get(taskId)?.status()?.state()?.isFinal == false

    override fun isTaskFinalized(taskId: String): Boolean = get(taskId)?.status()?.state()?.isFinal == true
}
