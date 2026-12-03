package com.example.condominio.controller

import com.example.condominio.model.ModoTransporte
import com.example.condominio.mqtt.ListenerMqtt
import com.example.condominio.mqtt.SituacaoDoListener
import com.example.condominio.mqtt.TransporteDeComandos
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

data class SituacaoDoEnvio(val transporte: ModoTransporte, val disponivel: Boolean, val bloqueio: String?)

data class DiagnosticoIoTDTOResponse(val recebimento: SituacaoDoListener, val envio: SituacaoDoEnvio)

@RestController
@Tag(name = "Dispositivos (plataforma)")
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/admin/dispositivos")
class DiagnosticoIoTController(private val listener: ListenerMqtt, private val transporte: TransporteDeComandos) {

    @Operation(summary = "Situação da conexão MQTT e contagem de mensagens (sem credenciais)")
    @GetMapping("/diagnostico")
    fun diagnostico(): DiagnosticoIoTDTOResponse {
        val bloqueio = transporte.indisponibilidade()
        return DiagnosticoIoTDTOResponse(listener.situacao(), SituacaoDoEnvio(transporte.modo, bloqueio == null, bloqueio))
    }
}
