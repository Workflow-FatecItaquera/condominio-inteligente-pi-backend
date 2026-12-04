package com.example.condominio.dto

import jakarta.validation.constraints.Positive
import java.time.Instant

data class VisitaDTORequest(
    @field:Positive
    val visitanteId: Long,

    @field:Positive
    val apartamentoId: Long,

    val inicioPrevisto: Instant? = null,

    val fimPrevisto: Instant? = null
)
