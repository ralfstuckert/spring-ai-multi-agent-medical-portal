package com.rst.multiagent.specialist

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import

/** Turns an application into a specialist agent, described by its `app.specialist` properties. */
@Configuration
@EnableConfigurationProperties(SpecialistAgentProperties::class)
@Import(
    SpecialistAgentService::class,
    SpecialistA2aConfiguration::class,
    JdbcCheckpointStore::class,
    JdbcTaskStore::class,
    McpProviderCatalog::class,
)
class SpecialistAgentConfiguration
