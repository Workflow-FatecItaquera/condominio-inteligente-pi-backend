package com.example.condominio.controller

import com.example.condominio.service.PainelService
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@Tag(name = "Painel", description = "Indicadores da tela inicial")
@SecurityRequirement(name = "bearerAuth")
class PainelController(private val service: PainelService) {

    @GetMapping("/api/indicadores")
    fun indicadores(@RequestParam(name = "condominioId", required = false) condominioId: Long?): Map<String, Any> =
        service.indicadores(condominioId)

    /** Ainda não há geração de notificações: a lista é sempre vazia. */
    @GetMapping("/api/notificacoes")
    fun notificacoes(): List<Any> = emptyList()
}
