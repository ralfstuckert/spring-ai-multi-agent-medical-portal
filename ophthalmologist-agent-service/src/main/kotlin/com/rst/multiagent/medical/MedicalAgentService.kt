package com.rst.multiagent.medical

import com.rst.multiagent.shared.A2AEnvelope
import com.rst.multiagent.shared.AgentReply
import com.rst.multiagent.shared.AppointmentSearchRequest
import com.rst.multiagent.shared.BookingConfirmation
import com.rst.multiagent.shared.KnownFact
import com.rst.multiagent.shared.RecommendationOption
import com.rst.multiagent.shared.WorkflowPhase
import com.rst.multiagent.shared.WorkflowState
import org.springframework.stereotype.Service
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.CompletableFuture

data class OphthalmologistSession(
    val city: String? = null,
    val appointmentDate: String? = null,
    val lastResults: List<RecommendationOption> = emptyList(),
    val selectedOption: RecommendationOption? = null,
    val phase: WorkflowPhase = WorkflowPhase.COLLECTING_REQUIREMENTS,
    val booking: BookingConfirmation? = null,
)

@Service
class OphthalmologistAgentService(
    private val properties: OphthalmologistAgentProperties,
    ophthalmologistCatalogClients: List<OphthalmologistCatalogClient>,
    private val sessionRepository: OphthalmologistSessionRepository,
) {
    private val providerClients = ophthalmologistCatalogClients.sortedBy { it.providerId }

    init {
        require(providerClients.isNotEmpty()) { "No ophthalmologist providers are configured." }
    }

    fun handle(envelope: A2AEnvelope): AgentReply {
        val message = envelope.latestUserMessage.trim()
        val existing = sessionRepository.findByConversationId(envelope.conversationId) ?: OphthalmologistSession()
        val updated = existing.enrichWith(message)

        return when {
            updated.phase == WorkflowPhase.AWAITING_CONFIRMATION ->
                handleConfirmation(envelope.conversationId, message, updated)

            updated.lastResults.isNotEmpty() ->
                handleSelection(envelope.conversationId, message, updated)

            updated.city == null || updated.appointmentDate == null ->
                buildReply(
                    envelope.conversationId,
                    updated,
                    missingInputPrompt(updated),
                )

            else -> runSearch(envelope.conversationId, updated)
        }
    }

    private fun handleConfirmation(
        conversationId: String,
        message: String,
        session: OphthalmologistSession,
    ): AgentReply {
        return when {
            message.isPositiveConfirmation() && session.selectedOption != null -> {
                val selectedOption = session.selectedOption
                val providerClient = providerClients.firstOrNull { it.providerId == selectedOption.providerId }
                    ?: throw IllegalStateException("No ophthalmologist provider is registered for ${selectedOption.providerId}")
                val booking = providerClient.book(selectedOption.id).ensureProvider(providerClient)
                buildReply(
                    conversationId,
                    session.copy(phase = WorkflowPhase.BOOKED, booking = booking),
                    "Gebucht: ${booking.summary} Referenz: ${booking.reference}",
                    booking = booking,
                )
            }

            message.isNegativeConfirmation() -> buildReply(
                conversationId,
                session.copy(selectedOption = null, phase = WorkflowPhase.SEARCH_RESULTS_READY),
                "Alles klar. Wähle einfach eine andere Option aus der letzten Liste.",
                recommendations = session.lastResults,
            )

            else -> buildReply(
                conversationId,
                session,
                "Bitte bestätige mit \"ja\" oder lehne mit \"nein\" ab.",
            )
        }
    }

    private fun handleSelection(
        conversationId: String,
        message: String,
        session: OphthalmologistSession,
    ): AgentReply {
        val selectedOption = session.resolveSelection(message)
        return if (selectedOption != null) {
            buildReply(
                conversationId,
                session.copy(selectedOption = selectedOption, phase = WorkflowPhase.AWAITING_CONFIRMATION),
                "Ich habe ${selectedOption.id} bei ${selectedOption.providerName} vorgemerkt: ${selectedOption.title} um ${selectedOption.start}. Soll ich den Termin buchen?",
                recommendations = session.lastResults,
            )
        } else {
            buildReply(
                conversationId,
                session,
                "Ich konnte keine Option zuordnen. Antworte bitte mit einer Optionsnummer oder der Option-ID.",
                recommendations = session.lastResults,
            )
        }
    }

    private fun runSearch(conversationId: String, session: OphthalmologistSession): AgentReply {
        val request = AppointmentSearchRequest(
            city = session.city!!,
            appointmentDate = session.appointmentDate!!,
        )
        val results = providerClients.searchAll(request, specialty = "ophthalmologist")
        return buildReply(
            conversationId,
            session.copy(lastResults = results, phase = WorkflowPhase.SEARCH_RESULTS_READY),
            "Ich habe ${results.size} Augenarztoptionen gefunden:\n${results.renderForAgent()}\nWähle bitte eine Optionsnummer.",
            recommendations = results,
        )
    }

    private fun buildReply(
        conversationId: String,
        session: OphthalmologistSession,
        message: String,
        recommendations: List<RecommendationOption> = session.lastResults,
        booking: BookingConfirmation? = session.booking,
    ): AgentReply {
        sessionRepository.save(conversationId, session)
        return AgentReply(
            assistantMessage = message,
            workflowState = WorkflowState(
                route = properties.agentName,
                phase = session.phase,
                context = buildMap {
                    put("specialty", "ophthalmologist")
                    session.city?.let { put("city", it) }
                    session.appointmentDate?.let { put("appointmentDate", it) }
                    session.selectedOption?.let { put("selectedOptionId", it.id) }
                    session.selectedOption?.providerId?.takeIf { it.isNotBlank() }?.let { put("providerId", it) }
                    session.selectedOption?.providerName?.takeIf { it.isNotBlank() }?.let { put("providerName", it) }
                    booking?.let { put("bookingReference", it.reference) }
                },
            ),
            knownFacts = buildFacts(session, booking),
            recommendations = recommendations,
            booking = booking,
        )
    }

    private fun buildFacts(session: OphthalmologistSession, booking: BookingConfirmation?): List<KnownFact> = buildList {
        add(KnownFact("agentName", properties.agentName))
        add(KnownFact("route", "ophthalmologist"))
        add(KnownFact("specialty", "ophthalmologist"))
        session.city?.let { add(KnownFact("city", it)) }
        session.appointmentDate?.let { add(KnownFact("appointmentDate", it)) }
        session.selectedOption?.let { add(KnownFact("selectedOptionId", it.id)) }
        session.selectedOption?.providerId?.takeIf { it.isNotBlank() }?.let { add(KnownFact("providerId", it)) }
        session.selectedOption?.providerName?.takeIf { it.isNotBlank() }?.let { add(KnownFact("providerName", it)) }
        booking?.let { add(KnownFact("bookingReference", it.reference)) }
    }

    private fun missingInputPrompt(session: OphthalmologistSession): String {
        val missing = buildList {
            if (session.city == null) add("Stadt")
            if (session.appointmentDate == null) add("Datum")
        }
        return "Mir fehlen noch: ${missing.joinToString(", ")}. Formuliere zum Beispiel: \"Morgen Augenarzt in Berlin\"."
    }

    private fun OphthalmologistSession.enrichWith(message: String): OphthalmologistSession {
        val lowerCaseMessage = message.lowercase()
        val cityMatch = Regex("in\\s+([A-Za-zÄÖÜäöüß ]+)", RegexOption.IGNORE_CASE).find(message)
        val isoDate = Regex("(20\\d{2}-\\d{2}-\\d{2})").find(message)?.groupValues?.get(1)
        val localDate = Regex("(\\d{1,2}\\.\\d{1,2}\\.\\d{4})").find(message)?.groupValues?.get(1)
            ?.let { LocalDate.parse(it, DateTimeFormatter.ofPattern("d.M.yyyy")).toString() }
        val relativeDate = when {
            lowerCaseMessage.contains("morgen") -> LocalDate.now().plusDays(1).toString()
            lowerCaseMessage.contains("heute") -> LocalDate.now().toString()
            else -> null
        }

        return copy(
            city = city ?: cityMatch?.groupValues?.get(1)?.trim(),
            appointmentDate = appointmentDate ?: isoDate ?: localDate ?: relativeDate,
            phase = if (phase == WorkflowPhase.ROUTING) WorkflowPhase.COLLECTING_REQUIREMENTS else phase,
        )
    }

    private fun OphthalmologistSession.resolveSelection(message: String): RecommendationOption? {
        val indexSelection = Regex("\\b(\\d+)\\b").find(message)?.groupValues?.get(1)?.toIntOrNull()
        if (indexSelection != null && indexSelection in 1..lastResults.size) {
            return lastResults[indexSelection - 1]
        }
        return lastResults.firstOrNull { message.contains(it.id, ignoreCase = true) }
    }

    private fun String.isPositiveConfirmation(): Boolean {
        val normalized = lowercase()
        return listOf("ja", "bitte buchen", "bestätige", "confirm", "mach das").any { normalized.contains(it) }
    }

    private fun String.isNegativeConfirmation(): Boolean {
        val normalized = lowercase()
        return listOf("nein", "doch nicht", "abbrechen", "stop").any { normalized.contains(it) }
    }

    private fun List<RecommendationOption>.renderForAgent(): String = mapIndexed { index, option ->
        "${index + 1}. ${option.title} | ${option.start} | ${option.priceLabel} | ${option.providerName}"
    }.joinToString("\n")

    private fun List<OphthalmologistCatalogClient>.searchAll(
        request: AppointmentSearchRequest,
        specialty: String,
    ): List<RecommendationOption> =
        map { client ->
            // Virtual threads inherit the caller's class loader; common pool threads cannot see
            // libraries nested in an executable JAR, which the MCP client loads via ServiceLoader.
            CompletableFuture.supplyAsync({
                client.search(request).options.map { option ->
                    option.ensureProvider(client, specialty)
                }
            }, Thread::startVirtualThread)
        }.flatMap { it.join() }
            .sortedWith(compareBy<RecommendationOption> { it.start }.thenBy { it.providerName }.thenBy { it.id })

    private fun RecommendationOption.ensureProvider(
        client: OphthalmologistCatalogClient,
        specialty: String,
    ): RecommendationOption = copy(
        providerId = providerId.ifBlank { client.providerId },
        providerName = providerName.ifBlank { client.providerName },
        specialty = this.specialty ?: specialty,
    )

    private fun BookingConfirmation.ensureProvider(client: OphthalmologistCatalogClient): BookingConfirmation = copy(
        providerId = providerId.ifBlank { client.providerId },
        providerName = providerName.ifBlank { client.providerName },
    )
}
