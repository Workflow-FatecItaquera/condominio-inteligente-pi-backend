package com.example.condominio.controller

import com.example.condominio.dto.AtivacaoDTORequest
import com.example.condominio.dto.DispositivoConfiguracaoDTORequest
import com.example.condominio.dto.SituacaoDispositivoDTOResponse
import com.example.condominio.mapper.DispositivoMapper
import com.example.condominio.model.Dispositivo
import com.example.condominio.service.ComandoDispositivoService
import com.example.condominio.service.DispositivoService
import com.example.condominio.service.LogMovimentoService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.*

@RestController
@Tag(name = "Dispositivos", description = "Equipamentos Lume Access do condomínio")
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/condominios/{cid}/dispositivos")
class DispositivoController(
    private val service: DispositivoService,
    private val eventos: LogMovimentoService,
    private val comandos: ComandoDispositivoService,
    private val mapper: DispositivoMapper
) {

    @Operation(summary = "Lista os equipamentos do condomínio (portaria e síndico)")
    @GetMapping
    fun listar(@PathVariable cid: Long) = service.listar(cid).map { resposta(cid, it) }

    @Operation(summary = "Detalhes técnicos de um equipamento")
    @GetMapping("/{id}")
    fun obter(@PathVariable cid: Long, @PathVariable id: Long) = resposta(cid, service.buscar(cid, id))

    @Operation(summary = "Situação do equipamento e disponibilidade da abertura para quem consulta")
    @GetMapping("/{id}/status")
    fun situacao(@PathVariable cid: Long, @PathVariable id: Long): SituacaoDispositivoDTOResponse {
        val dispositivo = service.buscar(cid, id)
        val abertura = comandos.disponibilidade(cid, dispositivo)
        return SituacaoDispositivoDTOResponse(
            resposta(cid, dispositivo), abertura.modo, abertura.motivo == null, abertura.motivo
        )
    }

    @Operation(summary = "Ativa no condomínio um equipamento autorizado, com o código de ativação (síndico)")
    @PostMapping("/ativar")
    fun ativar(@PathVariable cid: Long, @Valid @RequestBody dados: AtivacaoDTORequest) =
        resposta(cid, service.ativar(cid, dados))

    @Operation(summary = "Altera nome de exibição, localização e área comum (síndico)")
    @PutMapping("/{id}")
    fun configurar(
        @PathVariable cid: Long, @PathVariable id: Long, @Valid @RequestBody dados: DispositivoConfiguracaoDTORequest
    ) = resposta(cid, service.configurar(cid, id, dados))

    @Operation(summary = "Desativa o equipamento (síndico)")
    @PostMapping("/{id}/desativar")
    fun desativar(@PathVariable cid: Long, @PathVariable id: Long) = resposta(cid, service.desativar(cid, id))

    private fun resposta(cid: Long, d: Dispositivo) =
        mapper.toResponse(d, eventos.ultimoMovimento(cid, requireNotNull(d.id)))
}
