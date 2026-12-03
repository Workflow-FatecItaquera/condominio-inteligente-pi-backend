package com.example.condominio.dto

import io.swagger.v3.oas.annotations.media.Schema

data class CredenciaisDTO(
    @Schema(example = "admin@condominio.com")
    val email: String,
    @Schema(example = "sua-senha")
    val senha: String
)