package com.example.condominio.controller

import com.example.condominio.dto.LogMovimentoDTOResponse
import com.example.condominio.mapper.LogMovimentoMapper
import com.example.condominio.service.LogMovimentoService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

/** Todos os eventos, só para o administrador. A abertura existe apenas nas rotas do condomínio. */
@RestController
@Tag(name = "Logs de movimento (plataforma)", description = "Eventos recebidos por MQTT, somente administrador")
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/dispositivos")
class LogMovimentoController(
    private val service: LogMovimentoService,
    private val mapper: LogMovimentoMapper
) {

    @Operation(summary = "Todos os eventos, inclusive de equipamentos ainda sem condomínio")
    @GetMapping("/logs-movimento")
    fun lerTodos(): List<LogMovimentoDTOResponse> = service.lerTodos().map(mapper::toResponse)

    @Operation(summary = "Eventos de um deviceId em toda a plataforma")
    @GetMapping("/{deviceId}")
    fun listarPorDispositivo(@PathVariable("deviceId") deviceId: String): ResponseEntity<List<LogMovimentoDTOResponse>> {
        val resultado = service.listarPorDispositivo(deviceId)
        if (resultado.isEmpty()) return ResponseEntity.notFound().build()
        return ResponseEntity.ok(resultado.map(mapper::toResponse))
    }
}
