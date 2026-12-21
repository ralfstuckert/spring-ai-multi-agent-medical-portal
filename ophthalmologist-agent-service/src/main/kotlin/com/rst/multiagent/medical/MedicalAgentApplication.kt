package com.rst.multiagent.medical

import com.rst.multiagent.specialist.SpecialistAgentConfiguration
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.annotation.Import

@SpringBootApplication
@Import(SpecialistAgentConfiguration::class)
class OphthalmologistAgentApplication

fun main(args: Array<String>) {
    runApplication<OphthalmologistAgentApplication>(*args)
}
