package com.example.condominio.controller

import com.example.condominio.dto.AssociacaoDispositivoDTORequest
import com.example.condominio.dto.DiagnosticoIoTDTOResponse
import com.example.condominio.dto.DispositivoConfiguracaoDTORequest
import com.example.condominio.dto.SituacaoDispositivoDTOResponse
import com.example.condominio.dto.SituacaoEnvioDTOResponse
import com.example.condominio.mapper.DispositivoMapper
import com.example.condominio.model.Dispositivo
import com.example.condominio.service.ComandoDispositivoService
import com.example.condominio.service.DispositivoService
import com.example.condominio.service.LogMovimentoService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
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

    @Operation(summary = "Situação da conexão MQTT e do envio de comandos (portaria e síndico)")
    @GetMapping("/integracao")
    fun integracao(@PathVariable cid: Long): DiagnosticoIoTDTOResponse {
        service.exigirConsulta(cid)
        val bloqueio = eventos.envioIndisponivel()
        return DiagnosticoIoTDTOResponse(
            eventos.situacaoMqtt(), SituacaoEnvioDTOResponse(eventos.modoDeEnvio(), bloqueio == null, bloqueio)
        )
    }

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

    @Operation(summary = "Associa ao condomínio o equipamento com o identificador usado no Arduino (síndico)")
    @PostMapping
    fun associar(@PathVariable cid: Long, @Valid @RequestBody dados: AssociacaoDispositivoDTORequest) =
        ResponseEntity.status(HttpStatus.CREATED).body(resposta(cid, service.associar(cid, dados)))

    @Operation(summary = "Altera nome de exibição, localização e área comum (síndico)")
    @PutMapping("/{id}")
    fun configurar(
        @PathVariable cid: Long, @PathVariable id: Long, @Valid @RequestBody dados: DispositivoConfiguracaoDTORequest
    ) = resposta(cid, service.configurar(cid, id, dados))

    @Operation(summary = "Desvincula o equipamento, que pode ser associado novamente (síndico)")
    @DeleteMapping("/{id}")
    fun desvincular(@PathVariable cid: Long, @PathVariable id: Long): ResponseEntity<Void> {
        service.desvincular(cid, id)
        return ResponseEntity.noContent().build()
    }

    @Operation(summary = "Desativa o equipamento (síndico)")
    @PostMapping("/{id}/desativar")
    fun desativar(@PathVariable cid: Long, @PathVariable id: Long) = resposta(cid, service.desativar(cid, id))

    private fun resposta(cid: Long, d: Dispositivo) =
        mapper.toResponse(d, eventos.ultimoMovimento(cid, requireNotNull(d.id)))
}
