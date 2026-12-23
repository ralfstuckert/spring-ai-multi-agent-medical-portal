package com.rst.multiagent.shared

/** One bookable appointment. Options with the same [providerId] and [practiceId] are times of the same practice. */
data class RecommendationOption(
    val id: String,
    val title: String,
    val description: String,
    val start: String,
    val priceLabel: String,
    val providerId: String = "",
    val providerName: String = "",
    val specialty: String? = null,
    val practiceId: String = "",
    val address: String = "",
    /** Null if the provider does not name it. */
    val durationMinutes: Int? = null,
)

data class BookingConfirmation(
    val reference: String,
    val summary: String,
    val providerId: String = "",
    val providerName: String = "",
)

data class TransportSearchRequest(
    val origin: String,
    val destination: String,
    val travelDate: String,
)

data class AppointmentSearchRequest(
    val city: String,
    val appointmentDate: String,
)

data class SearchResponse(
    val options: List<RecommendationOption>,
)

data class BookingRequest(
    val optionId: String,
)

data class BookingResponse(
    val booking: BookingConfirmation,
)
