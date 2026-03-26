package com.rst.multiagent.medical

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication

@SpringBootApplication
@ConfigurationPropertiesScan
class OphthalmologistAgentApplication

fun main(args: Array<String>) {
    runApplication<OphthalmologistAgentApplication>(*args)
}
