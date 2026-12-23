package com.rst.multiagent.providermock

import com.rst.multiagent.shared.BookingConfirmation
import com.rst.multiagent.shared.RecommendationOption
import com.rst.multiagent.shared.SearchResponse
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.stereotype.Component

@ConfigurationProperties("app.provider")
data class ProviderProperties(
    val id: String = "",
    val name: String = "",
    val label: String = "",
    val specialty: String = "",
    val appointmentLabel: String = "",
    val referencePrefix: String = "",
    val practices: List<ProviderPractice> = emptyList(),
) {
    init {
        require(
            listOf(id, name, label, specialty, appointmentLabel, referencePrefix).all(String::isNotBlank) &&
                practices.isNotEmpty() && practices.all { it.slots.isNotEmpty() },
        ) {
            "Provider configuration (app.provider) is missing or incomplete. Start the mock with one of the profiles " +
                "dentist-a, dentist-b, ophthalmologist-a or ophthalmologist-b."
        }
    }
}

/** The city of the search is added to [title] and [address]. */
data class ProviderPractice(
    val id: String,
    val title: String,
    val description: String,
    val priceLabel: String,
    val address: String,
    val durationMinutes: Int,
    val slots: List<ProviderSlot> = emptyList(),
)

/** A free time of a practice; the date of the search is added to [time]. */
data class ProviderSlot(
    val id: String,
    val time: String,
)

@Component
class ProviderCatalog(
    private val properties: ProviderProperties,
) {

    fun search(city: String, appointmentDate: String): SearchResponse = SearchResponse(
        options = properties.practices.flatMap { practice ->
            practice.slots.map { slot ->
                RecommendationOption(
                    id = slot.id,
                    title = "${practice.title} $city",
                    description = practice.description,
                    start = "$appointmentDate ${slot.time}",
                    priceLabel = practice.priceLabel,
                    providerId = properties.id,
                    providerName = properties.name,
                    specialty = properties.specialty,
                    practiceId = practice.id,
                    address = "${practice.address}, $city",
                    durationMinutes = practice.durationMinutes,
                )
            }
        },
    )

    fun book(optionId: String): BookingConfirmation = BookingConfirmation(
        reference = "${properties.referencePrefix}-$optionId",
        summary = "${properties.appointmentLabel} $optionId wurde bei ${properties.name} reserviert.",
        providerId = properties.id,
        providerName = properties.name,
    )
}
