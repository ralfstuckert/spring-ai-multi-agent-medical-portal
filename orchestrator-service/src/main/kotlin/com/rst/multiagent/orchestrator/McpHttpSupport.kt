package com.rst.multiagent.orchestrator

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.web.servlet.FilterRegistrationBean
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.Ordered
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.cors.CorsConfiguration
import org.springframework.web.cors.UrlBasedCorsConfigurationSource
import org.springframework.web.filter.CorsFilter
import org.springframework.web.filter.OncePerRequestFilter

@Configuration
class McpHttpConfiguration(
    private val properties: OrchestratorProperties,
) {

    @Bean
    fun mcpCorsConfiguration(): CorsConfiguration =
        CorsConfiguration().apply {
            allowedOriginPatterns = properties.mcpAllowedOriginPatterns
            allowedMethods = listOf("GET", "POST", "DELETE", "OPTIONS")
            allowedHeaders = listOf("*")
            exposedHeaders = listOf("Mcp-Session-Id", "MCP-Session-Id")
            allowCredentials = false
            maxAge = 3600
        }

    @Bean
    fun mcpCorsFilter(mcpCorsConfiguration: CorsConfiguration): CorsFilter {
        val source = UrlBasedCorsConfigurationSource().apply {
            registerCorsConfiguration("/mcp", mcpCorsConfiguration)
            registerCorsConfiguration("/mcp/**", mcpCorsConfiguration)
        }

        return CorsFilter(source)
    }

    @Bean
    fun mcpPreflightFilter(
        @Value("\${spring.ai.mcp.server.streamable-http.mcp-endpoint:/mcp}")
        mcpEndpoint: String,
        mcpCorsConfiguration: CorsConfiguration,
    ): FilterRegistrationBean<OncePerRequestFilter> {
        val filter: OncePerRequestFilter = object : OncePerRequestFilter() {
            override fun doFilterInternal(
                request: HttpServletRequest,
                response: HttpServletResponse,
                filterChain: FilterChain,
            ) {
                val requestPath = request.requestURI.removePrefix(request.contextPath.orEmpty())
                val isMcpPath = requestPath == mcpEndpoint || requestPath.startsWith("$mcpEndpoint/")

                if (request.method != "OPTIONS" || !isMcpPath) {
                    filterChain.doFilter(request, response)
                    return
                }

                val origin = request.getHeader(HttpHeaders.ORIGIN)
                val allowedOrigin = origin?.let(mcpCorsConfiguration::checkOrigin)
                if (origin != null && allowedOrigin == null) {
                    response.status = HttpServletResponse.SC_FORBIDDEN
                    return
                }

                allowedOrigin?.let { response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, it) }
                response.setHeader(
                    HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS,
                    mcpCorsConfiguration.allowedMethods?.joinToString(", ").orEmpty(),
                )
                response.setHeader(
                    HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS,
                    "content-type, mcp-session-id, mcp-protocol-version, authorization",
                )
                response.setHeader(
                    HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS,
                    mcpCorsConfiguration.exposedHeaders?.joinToString(", ").orEmpty(),
                )
                response.setHeader(HttpHeaders.ACCESS_CONTROL_MAX_AGE, mcpCorsConfiguration.maxAge.toString())
                response.setHeader(HttpHeaders.VARY, "Origin, Access-Control-Request-Method, Access-Control-Request-Headers")
                response.status = HttpServletResponse.SC_NO_CONTENT
            }
        }

        return FilterRegistrationBean(filter).apply {
            order = Ordered.HIGHEST_PRECEDENCE
        }
    }
}

@RestController
class McpStatusController(
    @Value("\${spring.ai.mcp.server.name:orchestrator-mcp-server}")
    private val serverName: String,
    @Value("\${spring.ai.mcp.server.streamable-http.mcp-endpoint:/mcp}")
    private val mcpEndpoint: String,
) {

    @GetMapping("/", produces = [MediaType.TEXT_PLAIN_VALUE])
    fun root(): String = "$serverName available at $mcpEndpoint"
}
