package com.rst.multiagent.specialist

import org.springframework.ai.agent.a2a.server.autoconfigure.AdvertisedAgent
import org.springframework.ai.chat.model.ChatModel
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.context.annotation.Import
import java.time.Clock

/** Turns an application into a specialist agent, described by its `app.specialist` properties. */
@Configuration
@EnableConfigurationProperties(SpecialistAgentProperties::class)
@Import(
    SpecialistAgentService::class,
    SpecialistA2aConfiguration::class,
    AgentRegistration::class,
    JdbcCheckpointStore::class,
    JdbcTaskStore::class,
    McpProviderCatalog::class,
)
class SpecialistAgentConfiguration {

    @Bean
    fun clock(): Clock = Clock.systemDefaultZone()

    @Bean
    fun searchRequestReader(chatModel: ChatModel): SearchRequestReader = LlmSearchRequestReader(chatModel)
}

/** Registers the agent, if there is a registry. */
@Configuration(proxyBeanMethods = false)
class AgentRegistration {

    @Bean
    @ConditionalOnProperty("app.specialist.registry-url")
    fun agentRegistrar(agent: AdvertisedAgent, properties: SpecialistAgentProperties) = AgentRegistrar(
        agent.agentCard(),
        checkNotNull(properties.registryUrl),
        properties.registrationTtl,
        properties.heartbeatInterval,
    )
}
