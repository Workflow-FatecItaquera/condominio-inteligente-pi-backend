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
                // Sem corpo: o frontend exibe a própria mensagem em português para o 403.
                accessDeniedHandler = org.springframework.security.web.access.AccessDeniedHandler { _, resposta, _ ->
                    resposta.status = org.springframework.http.HttpStatus.FORBIDDEN.value()
                }
            }
            cors { configurationSource = origensDoFrontend() }
            formLogin { disable() }
            sessionManagement { sessionCreationPolicy = SessionCreationPolicy.STATELESS }
            authorizeHttpRequests {
                // documentação Swagger/OpenAPI (pública)
                authorize("/swagger-ui.html", permitAll)
                authorize("/swagger-ui/**", permitAll)
                authorize("/v3/api-docs/**", permitAll)

                // Preserva o status original quando o servlet encaminha uma falha para /error.
                authorize(
                    AndRequestMatcher(
                        DispatcherTypeRequestMatcher(DispatcherType.ERROR),
                        PathPatternRequestMatcher.withDefaults().matcher("/error")
                    ),
                    permitAll
                )
                authorize("/auth/**", permitAll)
                authorize("/public/**", permitAll)

                // eventos pelas rotas antigas: portaria e síndico, cada um no próprio condomínio; o restante
                // fica bloqueado, porque a abertura usa as rotas autorizadas de cada condomínio
                authorize(HttpMethod.GET, "/api/dispositivos/**", hasAnyRole("PORTARIA", "SINDICO"))
                authorize("/api/dispositivos/**", denyAll)

                // a própria conta (antes das regras gerais de usuários)
                authorize("/api/usuarios/me", authenticated)
                authorize("/api/usuarios/me/**", authenticated)

                // usuários: cada conta só altera ou desativa a si mesma (conferido no serviço)
                authorize(HttpMethod.PUT, "/api/usuarios/*/papeis", hasRole("SINDICO"))
                authorize(HttpMethod.POST, "/api/usuarios", hasRole("SINDICO"))
                authorize(HttpMethod.GET, "/api/usuarios/**", hasAnyRole("PORTARIA", "SINDICO"))
                authorize("/api/usuarios/**", authenticated)

                // condomínios: nas rotas aninhadas, o interceptor exige o vínculo e cada serviço confere a permissão
                authorize("/api/condominios/*/*/**", authenticated)
                // quem cadastra um condomínio vira síndico dele
                authorize(HttpMethod.POST, "/api/condominios", authenticated)
                authorize(HttpMethod.GET, "/api/condominios/**", authenticated)
                authorize("/api/condominios/**", hasRole("SINDICO"))

                // cobranças, pagamentos e despesas
                authorize(HttpMethod.GET, "/api/cobrancas/**", hasAnyRole("MORADOR", "SINDICO"))
                authorize("/api/cobrancas/**", hasRole("SINDICO"))
                authorize(HttpMethod.GET, "/api/pagamentos/**", hasAnyRole("MORADOR", "SINDICO"))
                authorize("/api/pagamentos/**", hasRole("SINDICO"))
                authorize("/api/despesas/**", hasRole("SINDICO"))

                // apartamentos
                authorize(HttpMethod.GET, "/api/apartamentos/**", authenticated)
                authorize("/api/apartamentos/**", hasRole("SINDICO"))
                
                // visitantes: a rota antiga está encerrada; visitantes e visitas ficam nas rotas do condomínio
                authorize("/api/visitantes/**", denyAll)

                // reservas
                authorize(HttpMethod.GET, "/api/reservas/**", authenticated)
                authorize("/api/reservas/**", hasAnyRole("MORADOR", "SINDICO"))

                // áreas comuns
                authorize(HttpMethod.GET, "/api/areascomuns/**", authenticated)
                authorize("/api/areascomuns/**", hasRole("SINDICO"))

                // encomendas
                authorize(HttpMethod.GET, "/api/encomendas/**", authenticated)
                authorize(HttpMethod.DELETE, "/api/encomendas/**", hasRole("SINDICO"))
                authorize("/api/encomendas/**", hasRole("PORTARIA"))

                // ocorrências: o serviço decide pelo vínculo, pela autoria e pela situação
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
