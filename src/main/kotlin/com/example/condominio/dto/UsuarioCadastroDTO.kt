package com.example.condominio.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class UsuarioCadastroDTO(
    @NotBlank(message = "Informe o nome.")
    @Size(min = 3, max = 100, message = "O nome precisa ter entre 3 e 100 caracteres.")
    @Schema(example = "Maria Souza")
    val nome: String = "",

    @Pattern(regexp = "(\\d{11})?", message = "O CPF precisa ter 11 dígitos.")
    @Schema(example = "12345678901", description = "Opcional")
    val cpf: String? = null,

    @NotBlank(message = "Informe o e-mail.")
    @Email(message = "Informe um e-mail válido.")
    @Size(max = 200, message = "O e-mail pode ter no máximo 200 caracteres.")
    @Schema(example = "maria@email.com")
    val email: String = "",

    @Size(min = 6, max = 50, message = "A senha precisa ter entre 6 e 50 caracteres.")
    @Schema(example = "senha123")
    val senha: String = "",

    @Size(min = 8, max = 20, message = "O telefone precisa ter de 8 a 20 caracteres.")
    @Schema(example = "11988887777")
    val telefone: String? = null
)
