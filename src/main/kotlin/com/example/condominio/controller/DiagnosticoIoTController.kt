package com.example.condominio.controller

import com.example.condominio.mqtt.ListenerMqtt
import com.example.condominio.mqtt.SituacaoDoListener
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

data class DiagnosticoIoTDTOResponse(val recebimento: SituacaoDoListener)

@RestController
@Tag(name = "Dispositivos (plataforma)")
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/admin/dispositivos")
class DiagnosticoIoTController(private val listener: ListenerMqtt) {

    @Operation(summary = "Situação da conexão MQTT e contagem de mensagens (sem credenciais)")
    @GetMapping("/diagnostico")
    fun diagnostico() = DiagnosticoIoTDTOResponse(listener.situacao())
}
