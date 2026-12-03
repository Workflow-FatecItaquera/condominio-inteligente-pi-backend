package com.example.condominio.dto

import java.time.Instant

data class EventoDispositivoDTOResponse(
    val id: Long,
    val dispositivoId: Long?,
    val deviceId: String,
    /** Nome de exibição atual do equipamento. */
    val nomeDispositivo: String,
    val eventType: String,
    val sensor: String,
    val macAddress: String,
    val ipAddress: String,
    /** Texto como o equipamento enviou (hora local, sem fuso); nulo se ele não tinha relógio. */
    val timestamp: String?,
    /** [timestamp] convertido para instante com o fuso configurado do equipamento. */
    val ocorridoEm: Instant?,
    val horarioDisponivel: Boolean,
    /** Quando o servidor recebeu. Não é a hora da movimentação. */
    val receivedAt: Instant,
    /** Indica que o LED da câmera foi acionado, não que exista uma fotografia. */
    val cameraTriggered: Boolean,
    /** Sempre falso: qualquer imagem exibida junto do evento é demonstrativa. */
    val imagemReal: Boolean = false
)

data class PaginaDTOResponse<T>(val content: List<T>, val total: Long)
