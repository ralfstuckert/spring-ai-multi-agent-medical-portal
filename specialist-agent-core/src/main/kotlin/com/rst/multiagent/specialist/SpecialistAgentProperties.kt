package com.rst.multiagent.specialist

import org.springframework.boot.context.properties.ConfigurationProperties
import java.time.Duration

@ConfigurationProperties("app.specialist")
data class SpecialistAgentProperties(
    val agentName: String,
    /** Technical name, part of the tool names of the providers, like `dentist`. */
    val specialty: String,
    /** German name used in replies, like `Zahnarzt`. */
    val doctorLabel: String,
    val databaseSchema: String,
    val providers: List<ProviderProperties>,
    val publicBaseUrl: String? = null,
    /** Icon of the specialty in the appointment view, as SVG path on a grid of 24 by 24. */
    val iconPath: String? = null,
    /** Hue of the specialty in the appointment view, from 0 to 359; without one the view uses its default. */
    val accentHue: Int? = null,
    /** Where the agent registers; without it the agent stays on its own, as in tests. */
    val registryUrl: String? = null,
    /** How long a registration counts without a heartbeat. */
    val registrationTtl: Duration = Duration.ofSeconds(15),
    val heartbeatInterval: Duration = Duration.ofSeconds(5),
) {
    init {
        require(databaseSchema.matches(Regex("[a-z_]+"))) {
            "app.specialist.database-schema may only contain lower case letters and underscores: $databaseSchema"
        }
        require(accentHue == null || accentHue in 0..359) { "app.specialist.accent-hue must be from 0 to 359: $accentHue" }
    }
}

data class ProviderProperties(
    val id: String,
    val name: String,
    val mcpUrl: String,
)
