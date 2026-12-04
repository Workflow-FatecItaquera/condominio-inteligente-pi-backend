package com.example.condominio.controller

import com.example.condominio.dto.DiagnosticoIoTDTOResponse
import com.example.condominio.dto.DispositivoEstoqueDTORequest
import com.example.condominio.dto.LiberacaoDTORequest
import com.example.condominio.dto.SituacaoEnvioDTOResponse
import com.example.condominio.mapper.DispositivoMapper
import com.example.condominio.model.StatusAtivacao
import com.example.condominio.service.DispositivoService
import com.example.condominio.service.LogMovimentoService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*

@RestController
@Tag(name = "Dispositivos (plataforma)", description = "Autorização de equipamentos pelo administrador")
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/admin/dispositivos")
class DispositivoAdminController(
    private val service: DispositivoService,
    private val mapper: DispositivoMapper,
    private val mqtt: LogMovimentoService
) {

    @Operation(summary = "Situação da conexão MQTT e contagem de mensagens")
    @GetMapping("/diagnostico")
    fun diagnostico(): DiagnosticoIoTDTOResponse {
        val bloqueio = mqtt.envioIndisponivel()
        return DiagnosticoIoTDTOResponse(
            mqtt.situacaoMqtt(), SituacaoEnvioDTOResponse(mqtt.modoDeEnvio(), bloqueio == null, bloqueio)
        )
    }

    @Operation(summary = "Todos os equipamentos, inclusive os pendentes vistos apenas no MQTT")
    @GetMapping
    fun listar(@RequestParam(required = false) status: StatusAtivacao?) =
        service.listarTodos(status).map(mapper::toResponse)

    @Operation(summary = "Registra um equipamento e o seu código de ativação")
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    fun registrar(@Valid @RequestBody dados: DispositivoEstoqueDTORequest) =
        mapper.toResponse(service.registrarNoEstoque(dados))

    @Operation(summary = "Libera um equipamento para nova ativação, com outro código")
    @PostMapping("/{id}/liberar")
    fun liberar(@PathVariable id: Long, @Valid @RequestBody dados: LiberacaoDTORequest) =
        mapper.toResponse(service.liberar(id, dados))
}
