package com.example.condominio.dto

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class CodigoVisitaDTORequest(
    @field:NotBlank @field:Size(max = 32)
    val codigo: String
)
