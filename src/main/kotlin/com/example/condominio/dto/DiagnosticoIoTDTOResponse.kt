package com.example.condominio.dto

data class DiagnosticoIoTDTOResponse(
    val recebimento: SituacaoMqttDTOResponse,
    val envio: SituacaoEnvioDTOResponse
)
