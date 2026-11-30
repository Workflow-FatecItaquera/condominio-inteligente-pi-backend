package com.example.condominio.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.PastOrPresent
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.time.LocalDate

data class DespesaDTORequest(
    @Positive(message = "O campo condominioId precisa ser informado")
    @Schema(example = "1")
    val condominioId: Long = 0,

    @NotBlank(message = "O campo descricao precisa ser preenchido")
    @Size(max = 255)
    @Schema(example = "Manutenção do elevador")
    val descricao: String = "",

    @NotBlank(message = "O campo categoria precisa ser preenchido")
    @Size(max = 50)
    @Schema(example = "Manutenção")
    val categoria: String = "",

    @Positive
    @Schema(example = "1200.50")
    val valor: BigDecimal = BigDecimal.ZERO,

    @Schema(example = "2026-12-15")
    val vencimento: LocalDate = LocalDate.now(),

    @PastOrPresent
    @Schema(example = "2026-11-28")
    val dataPagamento: LocalDate? = null
)