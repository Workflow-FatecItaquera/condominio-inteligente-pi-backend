package com.example.condominio.dto

import jakarta.validation.constraints.Size

data class MotivoVisitaDTORequest(
    @field:Size(max = 255)
    val motivo: String? = null
)
