package com.example.condominio.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size

data class AreaComumDTORequest(
    @Positive(message = "O campo condominioId precisa ser informado")
    @Schema(example = "1")
    val condominioId: Long = 0,

    @NotBlank(message = "O campo nome precisa ser preenchido")
    @Size(min = 3, max = 100)
    @Schema(example = "Salão de festas")
    val nome: String = "",

    @NotBlank(message = "O campo tipo precisa ser preenchido")
    @Size(max = 50)
    @Schema(example = "Lazer")
    val tipo: String = "",

    @Positive
    @Schema(example = "50")
    val capacidade: Int = 0,

    @Schema(example = "true")
    val active: Boolean = true,
    @Size(max = 255)
    @Schema(example = "https://exemplo.com/salao.png")
    val foto: String? = null
)