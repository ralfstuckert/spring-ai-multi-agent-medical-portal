package com.rst.multiagent.medical

import com.fasterxml.jackson.core.type.TypeReference
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.rst.multiagent.shared.BookingConfirmation
import com.rst.multiagent.shared.RecommendationOption
import com.rst.multiagent.shared.WorkflowPhase
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository
import java.sql.ResultSet

interface OphthalmologistSessionRepository {
    fun findByConversationId(conversationId: String): OphthalmologistSession?
    fun save(conversationId: String, session: OphthalmologistSession): OphthalmologistSession
}

@Repository
class JdbcOphthalmologistSessionRepository(
    private val jdbcClient: JdbcClient,
) : OphthalmologistSessionRepository {

    private val objectMapper = jacksonObjectMapper().registerModule(JavaTimeModule())

    override fun findByConversationId(conversationId: String): OphthalmologistSession? =
        jdbcClient.sql(
            """
            SELECT conversation_id,
                   city,
                   appointment_date,
                   last_results,
                   selected_option,
                   phase,
                   booking
            FROM ophthalmologist.sessions
            WHERE conversation_id = :conversationId
            """.trimIndent(),
        )
            .param("conversationId", conversationId)
            .query { rs, _ -> mapRow(rs) }
            .optional()
            .orElse(null)

    override fun save(conversationId: String, session: OphthalmologistSession): OphthalmologistSession {
        val params = mapOf(
            "conversationId" to conversationId,
            "city" to session.city,
            "appointmentDate" to session.appointmentDate,
            "lastResults" to objectMapper.writeValueAsString(session.lastResults),
            "selectedOption" to session.selectedOption?.let(objectMapper::writeValueAsString),
            "phase" to session.phase.name,
            "booking" to session.booking?.let(objectMapper::writeValueAsString),
        )

        val updated = jdbcClient.sql(
            """
            UPDATE ophthalmologist.sessions
            SET city = :city,
                appointment_date = :appointmentDate,
                last_results = :lastResults,
                selected_option = :selectedOption,
                phase = :phase,
                booking = :booking,
                updated_at = CURRENT_TIMESTAMP
            WHERE conversation_id = :conversationId
            """.trimIndent(),
        ).params(params).update()

        if (updated == 0) {
            jdbcClient.sql(
                """
                INSERT INTO ophthalmologist.sessions (
                    conversation_id,
                    city,
                    appointment_date,
                    last_results,
                    selected_option,
                    phase,
                    booking,
                    created_at,
                    updated_at
                ) VALUES (
                    :conversationId,
                    :city,
                    :appointmentDate,
                    :lastResults,
                    :selectedOption,
                    :phase,
                    :booking,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                )
                """.trimIndent(),
            ).params(params).update()
        }

        return session
    }

    private fun mapRow(rs: ResultSet): OphthalmologistSession = OphthalmologistSession(
        city = rs.getString("city"),
        appointmentDate = rs.getString("appointment_date"),
        lastResults = objectMapper.readValue(rs.getString("last_results"), RECOMMENDATIONS_TYPE),
        selectedOption = rs.getString("selected_option")?.let { objectMapper.readValue(it, RecommendationOption::class.java) },
        phase = WorkflowPhase.valueOf(rs.getString("phase")),
        booking = rs.getString("booking")?.let { objectMapper.readValue(it, BookingConfirmation::class.java) },
    )

    private companion object {
        val RECOMMENDATIONS_TYPE = object : TypeReference<List<RecommendationOption>>() {}
    }
}
