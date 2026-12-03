package com.example.condominio.dto

import java.time.Instant

/** Metadados da fotografia. Os bytes só saem pela rota `GET .../foto`. */
data class FotoVisitanteDTOResponse(
    val visitanteId: Long, val contentType: String, val tamanho: Int,
    val sha256: String, val atualizadaEm: Instant, val url: String
)

/** Caminho relativo (com o mesmo `Authorization`) da fotografia de um visitante. */
fun caminhoFotoVisitante(condominioId: Long, visitanteId: Long) =
    "/api/condominios/$condominioId/visitantes/$visitanteId/foto"
