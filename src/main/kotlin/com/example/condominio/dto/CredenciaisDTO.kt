package com.example.condominio.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty

data class CredenciaisDTO(
    @NotBlank(message = "Informe o e-mail.")
    @Schema(example = "maria@email.com")
    val email: String = "",

    @NotEmpty(message = "Informe a senha.")
    @Schema(example = "sua-senha")
    val senha: String = ""
)
