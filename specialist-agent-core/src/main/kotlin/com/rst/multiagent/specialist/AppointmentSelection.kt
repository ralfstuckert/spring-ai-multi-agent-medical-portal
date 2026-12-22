package com.rst.multiagent.specialist

import com.rst.multiagent.shared.RecommendationOption
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/** What a message of the patient says about the options of the list. */
sealed interface Selection {
    data class Found(val option: RecommendationOption) : Selection

    /** Several practices are free at the named time. */
    data class Ambiguous(val time: LocalTime, val options: List<RecommendationOption>) : Selection

    /** Nobody is free at the named time. */
    data class Unavailable(val time: LocalTime) : Selection

    data object None : Selection
}

/**
 * Recognizes the option a message names: by its ID, its time or its number in the list, in
 * this order, as IDs and times contain digits that are no numbers of the list. A time
 * nobody offers is reported and not taken as number.
 */
object AppointmentSelection {

    private const val HOUR = "([01]?\\d|2[0-3])"
    private const val MINUTE = "([0-5]\\d)(?!\\d)"

    /** `9:50`, `9.50 Uhr`, `9 Uhr` and `9 Uhr 50`; a dot without "Uhr" is part of a date. */
    private val TIME = Regex(
        "(?<![\\d.:])$HOUR(?::$MINUTE|\\.$MINUTE\\s*uhr|\\s*uhr(?:\\s+$MINUTE)?)",
        RegexOption.IGNORE_CASE,
    )
    private val DATE = Regex("\\d{4}-\\d{2}-\\d{2}|\\d{1,2}\\.\\s?\\d{1,2}\\.(?:\\d{4}|\\d{2})?")

    /** A number on its own, not one side of `9.50`, which may be a time. */
    private val NUMBER = Regex("(?<![\\p{L}\\p{N}-])(?<!\\d[.:])\\d+(?![\\p{L}\\p{N}]|[.:]\\d)")

    private val CONFIRMATION = wholeWords("ja", "jawohl", "bitte buchen", "bestätige", "bestätigen", "confirm", "mach das")
    private val DECLINE = wholeWords("nein", "doch nicht", "abbrechen", "stop", "stopp")

    /**
     * The option [message] names. With an option on [held], a message that names it and
     * another one means the other one, and a time means the practice of the held option first.
     */
    fun find(message: String, options: List<RecommendationOption>, held: RecommendationOption? = null): Selection {
        val byId = options.filter { idPattern(it.id).containsMatchIn(message) }
        byId.firstOrNull { it.id != held?.id }?.let { return Selection.Found(it) }

        val withoutIds = options.fold(message) { text, option -> idPattern(option.id).replace(text, " ") }
        val times = TIME.findAll(withoutIds).map { byTime(it.time(), options, held) }.toList()
        times.firstOrNull { !it.isHeld(held) }?.let { return it }

        val numbers = NUMBER.findAll(DATE.replace(TIME.replace(withoutIds, " "), " "))
            .mapNotNull { match -> match.value.toIntOrNull()?.let { options.getOrNull(it - 1) } }
            .toList()
        numbers.firstOrNull { it.id != held?.id }?.let { return Selection.Found(it) }

        val namesHeld = byId.isNotEmpty() || times.isNotEmpty() || numbers.isNotEmpty()
        return if (held != null && namesHeld) Selection.Found(held) else Selection.None
    }

    /** Whether the message agrees; one that also declines does not. */
    fun isConfirmation(message: String): Boolean = CONFIRMATION.containsMatchIn(message) && !isDecline(message)

    fun isDecline(message: String): Boolean = DECLINE.containsMatchIn(message)

    private fun byTime(time: LocalTime, options: List<RecommendationOption>, held: RecommendationOption?): Selection {
        val matches = options.filter { it.startTime()?.toLocalTime() == time }
        val samePractice = matches.filter { held != null && it.practiceKey() == held.practiceKey() }
        val candidates = samePractice.ifEmpty { matches }
        return when (candidates.size) {
            0 -> Selection.Unavailable(time)
            1 -> Selection.Found(candidates.single())
            else -> Selection.Ambiguous(time, candidates)
        }
    }

    private fun Selection.isHeld(held: RecommendationOption?) = held != null && this is Selection.Found && option.id == held.id

    private fun MatchResult.time(): LocalTime {
        val minute = groupValues.drop(2).firstOrNull { it.isNotEmpty() } ?: "0"
        return LocalTime.of(groupValues[1].toInt(), minute.toInt())
    }

    private fun idPattern(id: String) =
        Regex("(?<![\\p{L}\\p{N}-])${Regex.escape(id)}(?![\\p{L}\\p{N}]|-[\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)

    private fun wholeWords(vararg phrases: String) =
        Regex("(?<![\\p{L}\\p{N}])(?:${phrases.joinToString("|")})(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)
}

private val DISPLAY_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm 'Uhr'")

/** The start of the option; the providers write ISO date and time with `T` or a space. */
internal fun RecommendationOption.startTime(): LocalDateTime? =
    runCatching { LocalDateTime.parse(start.trim().replace(' ', 'T')) }.getOrNull()

/** The start as the patient reads it. */
internal fun RecommendationOption.displayStart(): String = startTime()?.format(DISPLAY_FORMAT) ?: start

/** Identifies the practice of the option; without a practice ID the option stands alone. */
internal fun RecommendationOption.practiceKey(): String =
    if (practiceId.isBlank()) "$providerId/option/$id" else "$providerId/practice/$practiceId"

/** The options grouped by practice, in the order of the list. */
internal fun List<RecommendationOption>.byPractice(): List<List<RecommendationOption>> = groupBy { it.practiceKey() }.values.toList()

/** Practice by practice, the one with the earliest option first, each sorted by start. */
internal fun List<RecommendationOption>.sortedByPractice(): List<RecommendationOption> =
    byPractice()
        .map { practice -> practice.sortedWith(compareBy({ it.start }, { it.id })) }
        .sortedWith(compareBy({ it.first().start }, { it.first().providerName }, { it.first().practiceKey() }))
        .flatten()
