package com.rst.multiagent.specialist

import com.rst.multiagent.shared.A2aProtocol
import com.rst.multiagent.shared.AgentReply
import com.rst.multiagent.shared.AppointmentSearchRequest
import com.rst.multiagent.shared.BookingConfirmation
import com.rst.multiagent.shared.KnownFact
import com.rst.multiagent.shared.RecommendationOption
import com.rst.multiagent.shared.WorkflowPhase
import com.rst.multiagent.shared.WorkflowState
import org.a2aproject.sdk.spec.Artifact
import org.a2aproject.sdk.spec.Part
import org.springframework.ai.agent.InteractionRequiredException
import org.springframework.ai.agent.checkpoint.CheckpointFeature
import org.springframework.ai.agent.checkpoint.CheckpointStore
import org.springframework.ai.agent.graph.GraphAgent
import org.springframework.ai.agent.graph.graphAgent
import org.springframework.core.ParameterizedTypeReference
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.CompletableFuture

data class SpecialistSession(
    val city: String? = null,
    val appointmentDate: String? = null,
    val lastResults: List<RecommendationOption> = emptyList(),
    val selectedOption: RecommendationOption? = null,
    val phase: WorkflowPhase = WorkflowPhase.COLLECTING_REQUIREMENTS,
    val booking: BookingConfirmation? = null,
)

/**
 * What flows through the dialog graph, and what a checkpoint keeps between two messages:
 * the session, the latest patient message and the reply to it.
 */
data class DialogState(
    val session: SpecialistSession = SpecialistSession(),
    val message: String = "",
    val reply: AgentReply? = null,
    /** Whether the sender of the latest message renders A2UI surfaces. */
    val surface: Boolean = false,
    /** Heading of the surface, if not the reply leads it. */
    val heading: String? = null,
    /** Asks for city or date in other words than usual, like after a date that is over. */
    val prompt: String? = null,
)

/**
 * The dialog of a specialist agent as a graph in A2A types, one run per A2A task. Each
 * reply interrupts the run, so the task waits for input, and the next message of the
 * task resumes it. The run ends with the booking, which completes the task:
 *
 * ```
 * start → empfangen → erfassen ─┬─ bestätigt ────────→ buchen → abschließen → end
 *                       ↑       ├─ Bestätigung offen → bestätigen ──┐
 *                       │       ├─ Ergebnisse da ────→ auswählen ───┤
 *                       │       ├─ Angaben fehlen ───→ nachfragen ──┤
 *                       │       └─ sonst ────────────→ suchen ──────┤
 *                       └────────────── warten ←────────────────────┘
 * ```
 */
@Service
class SpecialistAgentService(
    private val properties: SpecialistAgentProperties,
    providerCatalog: ProviderCatalog,
    private val checkpointStore: CheckpointStore,
    private val searchRequestReader: SearchRequestReader,
    private val clock: Clock,
) {
    private val providerClients = providerCatalog.clients.sortedBy { it.providerId }

    init {
        require(providerClients.isNotEmpty()) { "No ${properties.specialty} providers are configured." }
    }

    val dialog: GraphAgent<List<Part<*>>, List<Artifact>> = graphAgent {
        name(properties.agentName)
        enable(CheckpointFeature(checkpointStore))

        val empfangen = node<List<Part<*>>, DialogState>("empfangen") { parts -> received(SpecialistSession(), parts) }
        val erfassen = node<DialogState, DialogState>("erfassen") { state ->
            state.withSearchDetails().copy(reply = null)
        }
        val buchen = node<DialogState, DialogState>("buchen") { state -> book(state.session).copy(surface = state.surface) }
        val bestaetigen = node<DialogState, DialogState>("bestaetigen") { state ->
            handleOpenConfirmation(state.message, state.session).copy(surface = state.surface)
        }
        val auswaehlen = node<DialogState, DialogState>("auswaehlen") { state ->
            handleSelection(state.message, state.session).copy(surface = state.surface)
        }
        val nachfragen = node<DialogState, DialogState>("nachfragen") { state ->
            reply(state.session, state.prompt ?: missingInputPrompt(state.session)).copy(surface = state.surface)
        }
        val suchen = node<DialogState, DialogState>("suchen") { state -> runSearch(state.session).copy(surface = state.surface) }
        val warten = node<DialogState, DialogState>("warten") { state, ctx ->
            val parts = ctx.consumeResumeValue(PARTS_TYPE)
                ?: throw InteractionRequiredException(replyParts(state, ctx.runId.runId()), ctx.runId, ctx.path + "warten")
            received(state.session, parts)
        }
        val abschliessen = node<DialogState, List<Artifact>>("abschliessen") { state, ctx ->
            listOf(A2aProtocol.replyArtifact(checkNotNull(state.reply), surface(state, ctx.runId.runId())))
        }

        start then empfangen then erfassen
        // Edges are tested in the order they are added.
        edge(erfassen, buchen) { it.session.isAwaitingConfirmation() && it.isConfirmed() }
        edge(erfassen, bestaetigen) { it.session.isAwaitingConfirmation() }
        edge(erfassen, auswaehlen) { it.session.lastResults.isNotEmpty() }
        edge(erfassen, nachfragen) { it.session.city == null || it.session.appointmentDate == null }
        edge(erfassen, suchen)
        listOf(bestaetigen, auswaehlen, nachfragen, suchen).forEach { edge(it, warten) }
        edge(warten, erfassen)
        buchen then abschliessen then end
    }

    private fun received(session: SpecialistSession, parts: List<Part<*>>) = DialogState(
        session = session,
        message = A2aProtocol.text(parts).trim(),
        surface = A2uiAgentExecutor.surfaceRequested(parts),
    )

    private fun replyParts(state: DialogState, runId: String): List<Part<*>> =
        A2aProtocol.replyParts(checkNotNull(state.reply), surface(state, runId))

    /** The A2UI surface of the reply, one per task, if the sender renders surfaces. */
    private fun surface(state: DialogState, runId: String): List<Map<String, Any?>> =
        if (state.surface) {
            AppointmentSurface.messages(
                "appointment-$runId",
                checkNotNull(state.reply),
                properties.doctorLabel,
                properties.iconPath,
                state.heading,
                properties.accentHue,
            )
        } else {
            emptyList()
        }

    private fun SpecialistSession.isAwaitingConfirmation() = phase == WorkflowPhase.AWAITING_CONFIRMATION

    /** Agreed to the held option and to no other one. */
    private fun DialogState.isConfirmed(): Boolean {
        val held = session.selectedOption ?: return false
        val selection = AppointmentSelection.find(message, session.lastResults, held)
        return AppointmentSelection.agreesTo(held, message, LocalDate.now(clock)) && (selection == Selection.None || selection == Selection.Found(held))
    }

    private fun book(session: SpecialistSession): DialogState {
        val selectedOption = checkNotNull(session.selectedOption)
        val providerClient = providerClients.firstOrNull { it.providerId == selectedOption.providerId }
            ?: throw IllegalStateException("No ${properties.specialty} provider is registered for ${selectedOption.providerId}")
        val booking = providerClient.book(selectedOption.id).ensureProvider(providerClient)
        return reply(
            session.copy(phase = WorkflowPhase.BOOKED, booking = booking),
            "Gebucht: ${booking.summary} Referenz: ${booking.reference}",
            booking = booking,
        )
    }

    /**
     * The held option is not confirmed: the message names another one, declines, or is
     * unclear. Naming another option wins, even next to a yes or no.
     */
    private fun handleOpenConfirmation(message: String, session: SpecialistSession): DialogState {
        val held = session.selectedOption
        val selection = AppointmentSelection.find(message, session.lastResults, held)
        return when {
            selection is Selection.Found && selection.option.id != held?.id -> hold(session, selection.option)
            selection is Selection.Ambiguous -> reply(session, session.askForPractice(selection))
            selection is Selection.Unavailable ->
                reply(session, "Um ${selection.time} Uhr ist kein Termin frei. Der bisherige bleibt vorgemerkt: Bitte bestätige ihn mit \"ja\" oder nenne eine andere Zeit.")
            AppointmentSelection.isDecline(message) -> reply(
                session.copy(selectedOption = null, phase = WorkflowPhase.SEARCH_RESULTS_READY),
                "Alles klar. Wähle einfach einen anderen Termin:\n${session.lastResults.renderForAgent()}",
            )
            // Agreed, but not to the held option as it is
            held != null && AppointmentSelection.isConfirmation(message) -> reply(
                session,
                "Ich habe noch nichts gebucht. Vorgemerkt ist ${held.title} am ${held.displayStart()}. Soll es dabei bleiben? " +
                    "Antworte mit \"ja\" oder \"nein\" oder nenne eine andere Zeit.",
            )
            else -> reply(session, "Bitte bestätige mit \"ja\", lehne mit \"nein\" ab oder nenne eine andere Zeit.")
        }
    }

    private fun handleSelection(message: String, session: SpecialistSession): DialogState =
        when (val selection = AppointmentSelection.find(message, session.lastResults)) {
            is Selection.Found -> hold(session, selection.option)
            is Selection.Ambiguous -> reply(session, session.askForPractice(selection))
            is Selection.Unavailable ->
                reply(session, "Um ${selection.time} Uhr ist kein Termin frei. Antworte bitte mit einer anderen Uhrzeit, einer Optionsnummer oder der Option-ID.")
            Selection.None ->
                reply(session, "Ich konnte keine Option zuordnen. Antworte bitte mit einer Optionsnummer, einer Uhrzeit oder der Option-ID.")
        }

    private fun hold(session: SpecialistSession, option: RecommendationOption): DialogState = reply(
        session.copy(selectedOption = option, phase = WorkflowPhase.AWAITING_CONFIRMATION),
        "Ich habe ${option.id} bei ${option.providerName} vorgemerkt: ${option.title} um ${option.start}. Soll ich den Termin buchen?",
    ).copy(heading = "Passt dieser Termin?")

    /** In one line, as a view and the model of its host show only the first one. */
    private fun SpecialistSession.askForPractice(selection: Selection.Ambiguous): String {
        val practices = selection.options.joinToString(" oder ") { "${it.title} (Nummer ${lastResults.indexOf(it) + 1})" }
        return "Um ${selection.time} Uhr haben mehrere Praxen frei: $practices. Welche soll es sein?"
    }

    private fun runSearch(session: SpecialistSession): DialogState {
        val request = AppointmentSearchRequest(
            city = session.city!!,
            appointmentDate = session.appointmentDate!!,
        )
        val results = providerClients.searchAll(request, specialty = properties.specialty)
        return reply(
            session.copy(lastResults = results, phase = WorkflowPhase.SEARCH_RESULTS_READY),
            "Ich habe ${results.countLabel()} gefunden:\n${results.renderForAgent()}\nWähle bitte eine Optionsnummer oder Uhrzeit.",
            recommendations = results,
        )
    }

    private fun reply(
        session: SpecialistSession,
        message: String,
        recommendations: List<RecommendationOption> = session.lastResults,
        booking: BookingConfirmation? = session.booking,
    ): DialogState = DialogState(
        session = session,
        reply = AgentReply(
            assistantMessage = message,
            workflowState = WorkflowState(
                route = properties.agentName,
                phase = session.phase,
                context = buildMap {
                    put("specialty", properties.specialty)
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
        ),
    )

    private fun buildFacts(session: SpecialistSession, booking: BookingConfirmation?): List<KnownFact> = buildList {
        add(KnownFact("agentName", properties.agentName))
        add(KnownFact("route", properties.specialty))
        add(KnownFact("specialty", properties.specialty))
        session.city?.let { add(KnownFact("city", it)) }
        session.appointmentDate?.let { add(KnownFact("appointmentDate", it)) }
        session.selectedOption?.let { add(KnownFact("selectedOptionId", it.id)) }
        session.selectedOption?.providerId?.takeIf { it.isNotBlank() }?.let { add(KnownFact("providerId", it)) }
        session.selectedOption?.providerName?.takeIf { it.isNotBlank() }?.let { add(KnownFact("providerName", it)) }
        booking?.let { add(KnownFact("bookingReference", it.reference)) }
    }

    private fun missingInputPrompt(session: SpecialistSession): String {
        val missing = buildList {
            if (session.city == null) add("Stadt")
            if (session.appointmentDate == null) add("Datum")
        }
        return "Mir fehlen noch: ${missing.joinToString(", ")}. Formuliere zum Beispiel: \"Morgen ${properties.doctorLabel} in Berlin\"."
    }

    /**
     * Reads what the search still needs from the message. Once both are known the search has
     * run, and the rest of the dialog follows fixed rules, without a language model.
     */
    private fun DialogState.withSearchDetails(): DialogState {
        val known = SearchDetails(session.city, session.appointmentDate?.let(LocalDate::parse))
        if (known.city != null && known.date != null) return this
        val today = LocalDate.now(clock)
        val named = searchRequestReader.read(message, known, today)
            ?: return copy(prompt = "Ich konnte deine Nachricht gerade nicht auswerten. Bitte schicke sie noch einmal.")
        val date = named.date ?: known.date
        val isOver = date != null && date < today
        val updated = session.copy(
            city = named.city ?: known.city,
            appointmentDate = date?.takeUnless { isOver }?.toString(),
        )
        return copy(
            session = updated,
            prompt = if (isOver) "Der ${date?.format(DATE_FORMAT)} ist schon vorbei. ${missingInputPrompt(updated)}" else null,
        )
    }

    private fun List<RecommendationOption>.countLabel(): String {
        val practices = byPractice().size
        return "$size ${properties.doctorLabel}${if (size == 1) "termin" else "termine"} in $practices ${if (practices == 1) "Praxis" else "Praxen"}"
    }

    /** The options below their practice, numbered by their position in the list. */
    private fun List<RecommendationOption>.renderForAgent(): String {
        val numbers = withIndex().associate { (index, option) -> option to index + 1 }
        return byPractice().joinToString("\n") { practice ->
            val first = practice.first()
            "${first.title} | ${first.priceLabel} | ${first.providerName}\n" +
                practice.joinToString("\n") { "  ${numbers[it]}. ${it.displayStart()}" }
        }
    }

    private fun List<ProviderCatalogClient>.searchAll(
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
            .sortedByPractice()

    private fun RecommendationOption.ensureProvider(
        client: ProviderCatalogClient,
        specialty: String,
    ): RecommendationOption = copy(
        providerId = providerId.ifBlank { client.providerId },
        providerName = providerName.ifBlank { client.providerName },
        specialty = this.specialty ?: specialty,
    )

    private fun BookingConfirmation.ensureProvider(client: ProviderCatalogClient): BookingConfirmation = copy(
        providerId = providerId.ifBlank { client.providerId },
        providerName = providerName.ifBlank { client.providerName },
    )

    private companion object {
        val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
        val PARTS_TYPE = object : ParameterizedTypeReference<List<Part<*>>>() {}
    }
}
