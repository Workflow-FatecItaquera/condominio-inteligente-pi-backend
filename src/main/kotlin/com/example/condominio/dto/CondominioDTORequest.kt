package com.example.condominio.dto

import jakarta.validation.constraints.Email
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size

data class CondominioDTORequest(
    @NotBlank(message = "O campo nome precisa ser preenchido")
    @Size(min = 1, max = 100)
    @Schema(example = "Residencial Aurora")
    val nome: String = "",

    @NotBlank(message = "O campo rua precisa ser preenchido")
    @Size(max = 80)
    @Schema(example = "Rua das Flores")
    val rua: String = "",

    @Positive(message = "O número precisa ser positivo")
    @Schema(example = "120")
    val numero: Int = 0,

    @NotBlank(message = "O campo bairro precisa ser preenchido")
    @Size(max = 80)
    @Schema(example = "Itaquera")
    val bairro: String = "",

    @NotBlank(message = "O campo cidade precisa ser preenchido")
    @Size(max = 80)
    @Schema(example = "São Paulo")
    val cidade: String = "",

    @NotBlank(message = "O campo cnpj precisa ser preenchido")
    @Size(max = 14)
    @Pattern(regexp = "\\d{14}", message = "O CNPJ deve ter 14 dígitos, apenas números")
    @Schema(example = "12345678000199")
    val cnpj: String = "",

    @Size(max = 255)
    @Schema(example = "https://exemplo.com/predio.png")
    val foto: String? = null,

    @Schema(example = "true")
    val active: Boolean = true,

    @field:Pattern(regexp = "\\d{8}", message = "O CEP deve ter 8 dígitos")
    val cep: String? = null,

    @field:Pattern(regexp = "[A-Z]{2}", message = "A UF deve ter 2 letras maiúsculas")
    val uf: String? = null,

    @field:Size(max = 80)
    val complemento: String? = null,

    @field:Size(max = 500)
    val descricao: String? = null,

    @field:Size(max = 20)
    val telefoneContato: String? = null,

    @field:Email
    @field:Size(max = 200)
    val emailContato: String? = null
)
