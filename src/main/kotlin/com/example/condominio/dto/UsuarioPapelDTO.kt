package com.example.condominio.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.Pattern

data class UsuarioPapelDTO(
    @Pattern(
        regexp = "MORADOR|PORTARIA|SINDICO|ADMIN",
        message = "O papel deve ser MORADOR, PORTARIA, SINDICO ou ADMIN"
    )
    @Schema(example = "SINDICO")
    val papel: String = ""
)