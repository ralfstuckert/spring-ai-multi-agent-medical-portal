package com.rst.multiagent.providermock

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication

@SpringBootApplication
@ConfigurationPropertiesScan
class ProviderMcpMockApplication

fun main(args: Array<String>) {
    runApplication<ProviderMcpMockApplication>(*args)
}
