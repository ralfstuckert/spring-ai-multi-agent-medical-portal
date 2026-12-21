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
    val options: List<ProviderOption> = emptyList(),
) {
    init {
        require(
            listOf(id, name, label, specialty, appointmentLabel, referencePrefix).all(String::isNotBlank) &&
                options.isNotEmpty(),
        ) {
            "Provider configuration (app.provider) is missing or incomplete. Start the mock with one of the profiles " +
                "dentist-a, dentist-b, ophthalmologist-a or ophthalmologist-b."
        }
    }
}

/** The city and the date of the search are added to [title] and [time]. */
data class ProviderOption(
    val id: String,
    val title: String,
    val description: String,
    val time: String,
    val priceLabel: String,
)

@Component
class ProviderCatalog(
    private val properties: ProviderProperties,
) {

    fun search(city: String, appointmentDate: String): SearchResponse = SearchResponse(
        options = properties.options.map { option ->
            RecommendationOption(
                id = option.id,
                title = "${option.title} $city",
                description = option.description,
                start = "$appointmentDate ${option.time}",
                priceLabel = option.priceLabel,
                providerId = properties.id,
                providerName = properties.name,
                specialty = properties.specialty,
            )
        },
    )

    fun book(optionId: String): BookingConfirmation = BookingConfirmation(
        reference = "${properties.referencePrefix}-$optionId",
        summary = "${properties.appointmentLabel} $optionId wurde bei ${properties.name} reserviert.",
        providerId = properties.id,
        providerName = properties.name,
    )
}
