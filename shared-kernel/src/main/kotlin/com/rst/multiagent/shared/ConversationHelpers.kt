package com.rst.multiagent.shared

fun List<KnownFact>.toFactMap(): Map<String, String> = associate { it.key to it.value }

fun Map<String, String>.toKnownFacts(): List<KnownFact> = entries
    .sortedBy { it.key }
    .map { KnownFact(it.key, it.value) }

fun List<RecommendationOption>.renderOptions(): String = joinToString(separator = "\n") { option ->
    buildString {
        append("- ${option.id}: ${option.title} | ${option.start} | ${option.priceLabel}")
        option.providerName.takeIf { it.isNotBlank() }?.let { append(" | ").append(it) }
    }
}
