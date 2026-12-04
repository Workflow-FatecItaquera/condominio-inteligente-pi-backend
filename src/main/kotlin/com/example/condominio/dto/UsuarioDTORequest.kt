package com.example.condominio.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class UsuarioDTORequest(
    @NotBlank(message = "O campo nome precisa ser preenchido")
    @Size(min = 2, max = 100)
    @Schema(example = "Maria Souza")
    val nome: String = "",

    @Pattern(regexp = "(\\d{11})?", message = "O CPF deve ter 11 dígitos, apenas números")
    @Schema(example = "12345678901", description = "Opcional")
    val cpf: String? = null,

    @Size(min = 8, max = 20)
    @Schema(example = "11988887777")
    val telefone: String? = null,

    @Size(max = 255)
    @Schema(example = "https://exemplo.com/maria.png")
    val foto: String? = null
)