package com.example.condominio.dto

import java.time.Instant

data class EventoDispositivoDTOResponse(
    val id: Long,
    val dispositivoId: Long?,
    val deviceId: String,
    val nomeDispositivo: String,
    val eventType: String,
    val sensor: String,
    val macAddress: String,
    val ipAddress: String,
    val timestamp: String?,
    val ocorridoEm: Instant?,
    val horarioDisponivel: Boolean,
    val receivedAt: Instant,
    val cameraTriggered: Boolean,
    /** Sempre falso: qualquer imagem exibida junto do evento é demonstrativa. */
    val imagemReal: Boolean = false
)
