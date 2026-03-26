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

interface DentistSessionRepository {
    fun findByConversationId(conversationId: String): DentistSession?
    fun save(conversationId: String, session: DentistSession): DentistSession
}

@Repository
class JdbcDentistSessionRepository(
    private val jdbcClient: JdbcClient,
) : DentistSessionRepository {

    private val objectMapper = jacksonObjectMapper().registerModule(JavaTimeModule())

    override fun findByConversationId(conversationId: String): DentistSession? =
        jdbcClient.sql(
            """
            SELECT conversation_id,
                   city,
                   appointment_date,
                   last_results,
                   selected_option,
                   phase,
                   booking
            FROM dentist.sessions
            WHERE conversation_id = :conversationId
            """.trimIndent(),
        )
            .param("conversationId", conversationId)
            .query { rs, _ -> mapRow(rs) }
            .optional()
            .orElse(null)

    override fun save(conversationId: String, session: DentistSession): DentistSession {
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
            UPDATE dentist.sessions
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
                INSERT INTO dentist.sessions (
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

    private fun mapRow(rs: ResultSet): DentistSession = DentistSession(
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
