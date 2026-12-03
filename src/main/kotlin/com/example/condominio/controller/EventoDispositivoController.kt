package com.example.condominio.controller

import com.example.condominio.dto.EventoDispositivoDTOResponse
import com.example.condominio.mapper.LogMovimentoMapper
import com.example.condominio.service.LogMovimentoService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@Tag(name = "Eventos dos dispositivos", description = "Movimentações recebidas por MQTT, por condomínio")
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/condominios/{cid}")
class EventoDispositivoController(private val service: LogMovimentoService, private val mapper: LogMovimentoMapper) {

    @Operation(summary = "Histórico de eventos do condomínio, do mais recente para o mais antigo")
    @GetMapping("/eventos-dispositivos")
    fun doCondominio(
        @PathVariable cid: Long,
        @RequestParam(name = "pagina", defaultValue = "0") pagina: Int,
        @RequestParam(name = "tamanho", defaultValue = "20") tamanho: Int
    ) = mapper.toPagina(service.eventosDoCondominio(cid, pagina, tamanho))

    @Operation(summary = "Histórico de eventos de um equipamento")
    @GetMapping("/dispositivos/{id}/eventos")
    fun doDispositivo(
        @PathVariable cid: Long, @PathVariable id: Long,
        @RequestParam(name = "pagina", defaultValue = "0") pagina: Int,
        @RequestParam(name = "tamanho", defaultValue = "20") tamanho: Int
    ) = mapper.toPagina(service.eventosDoDispositivo(cid, id, pagina, tamanho))

    @Operation(summary = "Última movimentação detectada; 204 se nenhuma foi recebida")
    @GetMapping("/dispositivos/{id}/ultimo-movimento")
    fun ultimoMovimento(@PathVariable cid: Long, @PathVariable id: Long): ResponseEntity<EventoDispositivoDTOResponse> =
        service.ultimoMovimento(cid, id)?.let { ResponseEntity.ok(mapper.toEvento(it)) } ?: ResponseEntity.noContent().build()
}
