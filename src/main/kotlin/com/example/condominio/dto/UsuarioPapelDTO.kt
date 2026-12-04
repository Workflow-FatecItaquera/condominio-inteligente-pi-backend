package com.example.condominio.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.Pattern

data class UsuarioPapelDTO(
    @field:Pattern(regexp = "MORADOR|PORTARIA|SINDICO", message = "O papel deve ser MORADOR, PORTARIA ou SINDICO")
    @field:Schema(example = "PORTARIA")
    val papel: String = "",

    @field:Schema(example = "1")
    val condominioId: Long? = null
)
