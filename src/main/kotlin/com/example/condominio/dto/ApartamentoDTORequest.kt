package com.example.condominio.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size

data class ApartamentoDTORequest(
    @Positive(message = "O campo condominioId precisa ser informado")
    @Schema(example = "1")
    val condominioId: Long = 0,

    @NotBlank(message = "O campo bloco precisa ser preenchido")
    @Size(max = 10)
    @Schema(example = "A")
    val bloco: String = "",

    @Positive(message = "O número precisa ser positivo")
    @Schema(example = "101")
    val numero: Int = 0,

    @NotBlank(message = "O campo andar precisa ser preenchido")
    @Size(max = 10)
    @Schema(example = "1")
    val andar: String = "",

    @Size(max = 10)
    @Schema(example = "101")
    val interfone: String = "",

    @Schema(example = "true")
    val active: Boolean = true
)