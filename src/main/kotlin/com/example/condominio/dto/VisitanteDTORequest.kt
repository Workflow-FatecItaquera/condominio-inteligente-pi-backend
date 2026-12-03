package com.example.condominio.dto

import jakarta.validation.constraints.*

data class VisitanteDTORequest(
    @field:NotBlank @field:Size(min = 3, max = 100) val nome: String,
    @field:NotBlank @field:Size(min = 5, max = 20) val documento: String,
    @field:Size(min = 8, max = 20) val telefone: String? = null,
    @field:Email @field:Size(max = 100) val email: String? = null,
    @field:Size(max = 255) val foto: String? = null
)
