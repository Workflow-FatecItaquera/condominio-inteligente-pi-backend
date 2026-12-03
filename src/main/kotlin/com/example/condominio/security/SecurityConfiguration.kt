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
                authorize("/admin/**", hasRole("ADMIN"))

                // dispositivos (rotas legadas, sem vínculo com condomínio)
                // Eventos: somente administrador global. Todo o resto, incluindo a abertura do portão,
                // fica bloqueado até existir autorização condominial (ver documentacao/CONTRATO_IOT.md).
                authorize(HttpMethod.GET, "/api/dispositivos/**", hasRole("ADMIN"))
                authorize("/api/dispositivos/**", denyAll)

                // a própria conta (antes das regras gerais de usuários)
                authorize("/api/usuarios/me", authenticated)
                authorize("/api/usuarios/me/**", authenticated)

                // usuários
                authorize(HttpMethod.PUT, "/api/usuarios/*/papeis", hasRole("ADMIN"))
                authorize(HttpMethod.POST, "/api/usuarios", hasRole("ADMIN"))
                authorize(HttpMethod.GET, "/api/usuarios/**", hasAnyRole("PORTARIA", "SINDICO", "ADMIN"))
                authorize(HttpMethod.PUT, "/api/usuarios/**", hasAnyRole("SINDICO", "ADMIN"))
                authorize(HttpMethod.DELETE, "/api/usuarios/**", hasRole("ADMIN"))

                // condomínios
                // Rotas aninhadas dos módulos: o vínculo é exigido pelo CondominioMembroInterceptor
                // e a permissão específica pelo serviço de cada módulo.
                authorize("/api/condominios/*/*/**", authenticated)
                // cadastro autônomo: quem cria vira síndico de um condomínio pendente de verificação
                authorize(HttpMethod.POST, "/api/condominios", authenticated)
                authorize(HttpMethod.GET, "/api/condominios/**", authenticated)
                authorize(HttpMethod.PUT, "/api/condominios/**", hasAnyRole("SINDICO", "ADMIN"))
                authorize("/api/condominios/**", hasRole("ADMIN"))

                // cobranças, pagamentos e despesas
                authorize(HttpMethod.GET, "/api/cobrancas/**", hasAnyRole("MORADOR", "SINDICO", "ADMIN"))
                authorize("/api/cobrancas/**", hasAnyRole("SINDICO", "ADMIN"))
                authorize("/api/pagamentos/**", hasAnyRole("SINDICO", "ADMIN"))
                authorize("/api/despesas/**", hasAnyRole("SINDICO", "ADMIN"))

                // apartamentos
                authorize(HttpMethod.GET, "/api/apartamentos/**", authenticated)
                authorize("/api/apartamentos/**", hasAnyRole("SINDICO", "ADMIN"))
                
                // visitantes
                // Rota legada encerrada: visitantes e visitas existem somente dentro do condomínio
                // (/api/condominios/{cid}/visitantes e /visitas), autorizados pelo vínculo.
                authorize("/api/visitantes/**", denyAll)

                // reservas
                authorize(HttpMethod.GET, "/api/reservas/**", authenticated)
                authorize("/api/reservas/**", hasAnyRole("MORADOR", "SINDICO", "ADMIN"))

                // áreas comuns
                authorize(HttpMethod.GET, "/api/areascomuns/**", authenticated)
                authorize("/api/areascomuns/**", hasAnyRole("SINDICO", "ADMIN"))

                // encomendas
                authorize(HttpMethod.GET, "/api/encomendas/**", authenticated)
                authorize(HttpMethod.DELETE, "/api/encomendas/**", hasRole("ADMIN"))
                authorize("/api/encomendas/**", hasAnyRole("PORTARIA", "ADMIN"))

                // ocorrências
                authorize(HttpMethod.GET, "/api/ocorrencias/**", authenticated)
                authorize(HttpMethod.POST, "/api/ocorrencias/**", authenticated)
                authorize("/api/ocorrencias/**", hasAnyRole("SINDICO", "ADMIN"))


                authorize(anyRequest, authenticated)
            }
            addFilterBefore<UsernamePasswordAuthenticationFilter>(jwtAuthenticationFilter)
        }
        return http.build()
    }

    @Bean
    fun origensDoFrontend(): org.springframework.web.cors.CorsConfigurationSource {
        val config = org.springframework.web.cors.CorsConfiguration().apply {
            allowedOriginPatterns = listOf("http://localhost:[*]", "http://127.0.0.1:[*]")
            allowedMethods = listOf("GET", "POST", "PUT", "DELETE", "OPTIONS")
            allowedHeaders = listOf("Authorization", "Content-Type", "Accept", "X-Perfil", "X-Condominio")
        }
        return org.springframework.web.cors.UrlBasedCorsConfigurationSource().apply {
            registerCorsConfiguration("/auth/**", config)
            registerCorsConfiguration("/api/**", config)
            // Gestão de equipamentos pela plataforma; a autorização continua sendo hasRole("ADMIN").
            registerCorsConfiguration("/admin/**", config)
        }
    }
}
