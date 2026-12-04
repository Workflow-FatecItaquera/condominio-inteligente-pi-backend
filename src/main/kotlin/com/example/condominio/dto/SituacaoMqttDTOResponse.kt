package com.example.condominio.dto

import java.time.Instant

data class SituacaoMqttDTOResponse(
    val habilitado: Boolean,
    val conectado: Boolean,
    val broker: String,
    val topico: String,
    val inscrito: Boolean,
    val mensagensRecebidas: Long,
    val mensagensRecusadas: Long,
    val ultimaRecusa: String?,
    val ultimaRecusaEm: Instant?
)
