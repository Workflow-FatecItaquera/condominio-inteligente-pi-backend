package com.example.condominio.config

import io.swagger.v3.oas.models.Components
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Contact
import io.swagger.v3.oas.models.info.Info
import io.swagger.v3.oas.models.security.SecurityScheme
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Configuração global da documentação OpenAPI 3 (Swagger UI).
 *
 * - Swagger UI: /swagger-ui.html
 * - Contrato OpenAPI (JSON): /v3/api-docs
 */
@Configuration
class OpenApiConfiguration {

    companion object {
        const val BEARER_AUTH = "bearerAuth"
    }

    @Bean
    fun condominioOpenAPI(): OpenAPI {
        return OpenAPI()
            .info(
                Info()
                    .title("API Condomínio Inteligente")
                    .version("0.0.1")
                    .description(
                        """
                        API REST para gestão de condomínios, usuários, apartamentos, visitantes, reservas de áreas comuns, 
                        encomendas, ocorrências, cobranças, pagamentos e despesas.

                        **Como autenticar no Swagger UI**
                        1. Chame `POST /auth/signin` com e-mail e senha.
                        2. Copie o token JWT retornado no corpo da resposta.
                        3. Clique em **Authorize** (cadeado), cole o token (sem o prefixo `Bearer`) e confirme.
                        4. Os endpoints `/api/**` passam a enviar o header `Authorization: Bearer <token>`.

                        **Papéis:** MORADOR, PORTARIA, SINDICO e ADMIN (cada endpoint exige um subconjunto deles).
                        """.trimIndent()
                    )
                    .contact(Contact().name("Grupo Workflow - Fatec Itaquera"))
            )
            .components(
                Components().addSecuritySchemes(
                    BEARER_AUTH,
                    SecurityScheme()
                        .name(BEARER_AUTH)
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Token JWT obtido em POST /auth/signin")
                )
            )
    }
}
