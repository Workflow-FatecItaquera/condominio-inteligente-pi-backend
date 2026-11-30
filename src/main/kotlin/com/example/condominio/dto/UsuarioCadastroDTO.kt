package com.example.condominio.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class UsuarioCadastroDTO(
    @NotBlank(message = "O campo nome precisa ser preenchido")
    @Size(min = 3, max = 100)
    @Schema(example = "Maria Souza")
    val nome: String = "",

    @Pattern(regexp = "\\d{11}", message = "O CPF deve ter 11 dígitos, apenas números")
    @Schema(example = "12345678901")
    val cpf: String = "",

    @NotBlank(message = "O campo email precisa ser preenchido")
    @Email
    @Schema(example = "maria@email.com")
    val email: String = "",

    @Size(min = 6, max = 50, message = "A senha precisa ter entre 6 e 50 caracteres")
    @Schema(example = "senha123")
    val senha: String = "",

    @Size(min = 8, max = 20)
    @Schema(example = "11988887777")
    val telefone: String? = null
)