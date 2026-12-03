package com.example.condominio.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.Pattern

data class UsuarioPapelDTO(
    @Pattern(
        regexp = "MORADOR|PORTARIA|SINDICO|ADMIN|USUARIO",
        message = "O papel deve ser MORADOR, PORTARIA, SINDICO, ADMIN ou USUARIO"
    )
    @Schema(example = "SINDICO")
    val papel: String = "",

    /** Obrigatório para MORADOR, PORTARIA e SINDICO; proibido para ADMIN e USUARIO. */
    val condominioId: Long? = null
)