package com.rst.multiagent.specialist

import com.rst.multiagent.shared.A2ui
import org.a2aproject.sdk.server.agentexecution.AgentExecutor
import org.a2aproject.sdk.server.events.InMemoryQueueManager
import org.a2aproject.sdk.server.events.MainEventBus
import org.a2aproject.sdk.server.events.MainEventBusProcessor
import org.a2aproject.sdk.server.requesthandlers.DefaultRequestHandler
import org.a2aproject.sdk.server.requesthandlers.RequestHandler
import org.a2aproject.sdk.spec.AgentCapabilities
import org.a2aproject.sdk.spec.AgentCard
import org.a2aproject.sdk.spec.AgentExtension
import org.a2aproject.sdk.spec.AgentInterface
import org.a2aproject.sdk.spec.AgentSkill
import org.a2aproject.sdk.spec.TransportProtocol
import org.springframework.ai.agent.a2a.server.AgentExecutorAdapter
import org.springframework.ai.agent.a2a.server.autoconfigure.AdvertisedAgent
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.env.Environment
import org.springframework.util.ReflectionUtils
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Offers the dialog of the specialist agent over A2A 1.0 (HTTP+JSON), served by the
 * auto-configuration of Spring AI Agent, with the tasks kept in Postgres.
 */
@Configuration(proxyBeanMethods = false)
class SpecialistA2aConfiguration {

    /** Runs the tasks; virtual threads see the libraries nested in an executable JAR. */
    @Bean(destroyMethod = "shutdown")
    fun a2aTaskExecutor(): ExecutorService = Executors.newVirtualThreadPerTaskExecutor()

    @Bean
    fun advertisedAgent(
        properties: SpecialistAgentProperties,
        service: SpecialistAgentService,
        taskStore: JdbcTaskStore,
        a2aTaskExecutor: ExecutorService,
        environment: Environment,
    ): AdvertisedAgent {
        val baseUrl = properties.publicBaseUrl
            ?: "http://localhost:${environment.getProperty("server.port", "8080")}"
        return AdvertisedAgent(
            agentCard(properties, baseUrl),
            requestHandler(A2uiAgentExecutor(AgentExecutorAdapter.builder(service.dialog).build()), taskStore, a2aTaskExecutor),
        )
    }

    private fun agentCard(properties: SpecialistAgentProperties, baseUrl: String): AgentCard {
        val specialty = properties.specialty
        return AgentCard.builder()
            .name(properties.agentName)
            .description("A2A $specialty specialist for the medical services portal.")
            .version("0.1.0")
            .capabilities(
                AgentCapabilities.builder()
                    .streaming(false)
                    .pushNotifications(false)
                    .extensions(
                        listOf(
                            AgentExtension(
                                "Describes each reply as A2UI 1.0 surface in the basic catalog, if the message announces a renderer.",
                                A2ui.agentCapabilities,
                                false,
                                A2ui.EXTENSION_URI,
                            ),
                        ),
                    )
                    .build(),
            )
            .defaultInputModes(listOf("text/plain"))
            .defaultOutputModes(listOf("text/plain", "application/json"))
            .skills(
                listOf(
                    skill(
                        "search_${specialty}_appointments",
                        "Search $specialty appointments",
                        "Find and compare $specialty appointments across connected providers.",
                    ),
                    skill(
                        "book_${specialty}_appointment",
                        "Book $specialty appointment",
                        "Reserve the selected $specialty appointment with the responsible provider.",
                    ),
                ),
            )
            .supportedInterfaces(listOf(AgentInterface(TransportProtocol.HTTP_JSON.asString(), baseUrl, null, "1.0")))
            .build()
    }

    private fun skill(id: String, name: String, description: String): AgentSkill =
        AgentSkill.builder().id(id).name(name).description(description).tags(listOf("medical", "appointments")).build()

    /** Like the request handler of `AdvertisedAgent.of(...)`, but with the tasks in Postgres. */
    private fun requestHandler(
        agentExecutor: AgentExecutor,
        taskStore: JdbcTaskStore,
        executor: ExecutorService,
    ): RequestHandler {
        val eventBus = MainEventBus()
        val queueManager = InMemoryQueueManager(taskStore, eventBus)
        // Push notifications are not supported: a no-op sender is enough
        val eventBusProcessor = MainEventBusProcessor(eventBus, taskStore, { _, _ -> }, queueManager)
        val requestHandler = DefaultRequestHandler.builder()
            .agentExecutor(agentExecutor)
            .taskStore(taskStore)
            .queueManager(queueManager)
            .mainEventBusProcessor(eventBusProcessor)
            .executor(executor)
            .eventConsumerExecutor(executor)
            .authorizationRequired(false)
            .pushNotificationsEnabled(false)
            .build()
        // Same timeouts as Spring AI Agent sets, the SDK offers no setter for them
        setTimeout(requestHandler, "agentCompletionTimeoutSeconds", 120)
        setTimeout(requestHandler, "consumptionCompletionTimeoutSeconds", 10)
        return requestHandler
    }

    private fun setTimeout(requestHandler: DefaultRequestHandler, name: String, seconds: Int) {
        val field = checkNotNull(ReflectionUtils.findField(DefaultRequestHandler::class.java, name)) {
            "No field $name in DefaultRequestHandler"
        }
        ReflectionUtils.makeAccessible(field)
        ReflectionUtils.setField(field, requestHandler, seconds)
    }
}
