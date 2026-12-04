package com.example.condominio.dto

import java.time.Instant

data class FotoVisitanteDTOResponse(
    val visitanteId: Long, val contentType: String, val tamanho: Int,
    val sha256: String, val atualizadaEm: Instant, val url: String
)

fun caminhoFotoVisitante(condominioId: Long, visitanteId: Long) =
    "/api/condominios/$condominioId/visitantes/$visitanteId/foto"
