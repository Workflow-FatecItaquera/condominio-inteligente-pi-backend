package com.example.condominio.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.PastOrPresent
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size
import java.time.LocalDateTime

data class EncomendaDTORequest(
    @Positive(message = "O campo apartamentoId precisa ser informado")
    @Schema(example = "1")
    val apartamentoId: Long = 0,

    @NotBlank(message = "O campo descricao precisa ser preenchido")
    @Size(max = 255)
    @Schema(example = "Caixa de papelão média")
    val descricao: String = "",

    @NotBlank(message = "O campo codigo precisa ser preenchido")
    @Size(max = 50)
    @Schema(example = "BR123456789")
    val codigo: String = "",

    @PastOrPresent
    @Schema(example = "2026-11-28T10:30:00")
    val recebidaEm: LocalDateTime = LocalDateTime.now(),

    @PastOrPresent
    @Schema(example = "2026-11-28T18:00:00")
    val retiradaEm: LocalDateTime? = null,

    @NotBlank(message = "O campo status precisa ser preenchido")
    @Size(min = 3, max = 30)
    @Schema(example = "AGUARDANDO")
    val status: String = ""
)
