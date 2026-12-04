package com.example.condominio.security

import com.example.condominio.service.UsuarioService
import jakarta.servlet.DispatcherType
import org.springframework.beans.factory.ObjectProvider
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.invoke
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher
import org.springframework.security.web.util.matcher.AndRequestMatcher
import org.springframework.security.web.util.matcher.DispatcherTypeRequestMatcher

@Configuration
class SecurityConfiguration(
    private val jwtUtils: JwtUtils,
    private val usuarioServiceProvider: ObjectProvider<UsuarioService>
) {

    @Bean
    fun jwtAuthenticationFilter(): JwtAuthenticationFilter {
        return JwtAuthenticationFilter(jwtUtils, usuarioServiceProvider)
    }

    @Bean
    fun passwordEncoder(): PasswordEncoder {
        return BCryptPasswordEncoder()
    }

    @Bean
    fun authenticationManager(
        configuration: AuthenticationConfiguration
    ): AuthenticationManager {
        return configuration.authenticationManager
    }

    @Bean
    fun filterChain(http: HttpSecurity, jwtAuthenticationFilter: JwtAuthenticationFilter): SecurityFilterChain {
        http {
            csrf { disable() }
            exceptionHandling {
                authenticationEntryPoint = org.springframework.security.web.authentication.HttpStatusEntryPoint(
                    org.springframework.http.HttpStatus.UNAUTHORIZED
                )
                accessDeniedHandler = org.springframework.security.web.access.AccessDeniedHandler { _, resposta, _ ->
                    resposta.status = org.springframework.http.HttpStatus.FORBIDDEN.value()
                }
            }
            cors { configurationSource = origensDoFrontend() }
            formLogin { disable() }
            sessionManagement { sessionCreationPolicy = SessionCreationPolicy.STATELESS }
            authorizeHttpRequests {
                authorize("/swagger-ui.html", permitAll)
                authorize("/swagger-ui/**", permitAll)
                authorize("/v3/api-docs/**", permitAll)

                authorize(
                    AndRequestMatcher(
                        DispatcherTypeRequestMatcher(DispatcherType.ERROR),
                        PathPatternRequestMatcher.withDefaults().matcher("/error")
                    ),
                    permitAll
                )
                authorize("/auth/**", permitAll)
                authorize("/public/**", permitAll)

                authorize(HttpMethod.GET, "/api/dispositivos/**", hasAnyRole("PORTARIA", "SINDICO"))
                authorize("/api/dispositivos/**", denyAll)

                authorize("/api/usuarios/me", authenticated)
                authorize("/api/usuarios/me/**", authenticated)

                authorize(HttpMethod.PUT, "/api/usuarios/*/papeis", hasRole("SINDICO"))
                authorize(HttpMethod.POST, "/api/usuarios", hasRole("SINDICO"))
                authorize(HttpMethod.GET, "/api/usuarios/**", hasAnyRole("PORTARIA", "SINDICO"))
                authorize("/api/usuarios/**", authenticated)

                authorize("/api/condominios/*/*/**", authenticated)
                authorize(HttpMethod.POST, "/api/condominios", authenticated)
                authorize(HttpMethod.GET, "/api/condominios/**", authenticated)
                authorize("/api/condominios/**", hasRole("SINDICO"))

                authorize(HttpMethod.GET, "/api/cobrancas/**", hasAnyRole("MORADOR", "SINDICO"))
                authorize("/api/cobrancas/**", hasRole("SINDICO"))
                authorize(HttpMethod.GET, "/api/pagamentos/**", hasAnyRole("MORADOR", "SINDICO"))
                authorize("/api/pagamentos/**", hasRole("SINDICO"))
                authorize("/api/despesas/**", hasRole("SINDICO"))

                authorize(HttpMethod.GET, "/api/apartamentos/**", authenticated)
                authorize("/api/apartamentos/**", hasRole("SINDICO"))
                
                authorize("/api/visitantes/**", denyAll)

                authorize(HttpMethod.GET, "/api/reservas/**", authenticated)
                authorize("/api/reservas/**", hasAnyRole("MORADOR", "SINDICO"))

                authorize(HttpMethod.GET, "/api/areascomuns/**", authenticated)
                authorize("/api/areascomuns/**", hasRole("SINDICO"))

                authorize(HttpMethod.GET, "/api/encomendas/**", authenticated)
                authorize(HttpMethod.DELETE, "/api/encomendas/**", hasRole("SINDICO"))
                authorize("/api/encomendas/**", hasRole("PORTARIA"))

                authorize("/api/ocorrencias/**", authenticated)


                authorize(anyRequest, authenticated)
            }
            addFilterBefore<UsernamePasswordAuthenticationFilter>(jwtAuthenticationFilter)
        }
        return http.build()
    }

    @Bean
    fun origensDoFrontend(): org.springframework.web.cors.CorsConfigurationSource {
        val config = org.springframework.web.cors.CorsConfiguration().apply {
            allowedOriginPatterns = listOf("http://localhost:[*]", "http://127.0.0.1:[*]", "http://[::1]:[*]")
            allowedMethods = listOf("GET", "POST", "PUT", "DELETE", "OPTIONS")
            allowedHeaders = listOf("Authorization", "Content-Type", "Accept", "X-Perfil", "X-Condominio")
        }
        return org.springframework.web.cors.UrlBasedCorsConfigurationSource().apply {
            registerCorsConfiguration("/auth/**", config)
            registerCorsConfiguration("/api/**", config)
        }
    }
}
