package com.rst.multiagent.registry

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.annotation.Bean
import java.time.Clock

/** The directory of the running agents: they register here, the orchestrator finds them here. */
@SpringBootApplication
class AgentRegistryApplication {

    @Bean
    fun clock(): Clock = Clock.systemUTC()
}

fun main(args: Array<String>) {
    runApplication<AgentRegistryApplication>(*args)
}
