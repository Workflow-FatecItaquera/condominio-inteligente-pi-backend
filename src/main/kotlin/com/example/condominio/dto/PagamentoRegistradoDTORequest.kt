package com.example.condominio.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.PastOrPresent
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.time.LocalDate

data class PagamentoRegistradoDTORequest(
    @Positive(message = "O campo cobrancaId precisa ser informado")
    @Schema(example = "1")
    val cobrancaId: Long = 0,

    @Positive
    @Schema(example = "450.00")
    val valor: BigDecimal = BigDecimal.ZERO,

    @PastOrPresent
    @Schema(example = "2026-11-28")
    val dataPagamento: LocalDate = LocalDate.now(),

    @NotBlank(message = "O campo formaPagamento precisa ser preenchido")
    @Size(max = 30)
    @Schema(example = "PIX")
    val formaPagamento: String = "",

    @Positive(message = "O campo confirmadoPorId precisa ser informado")
    @Schema(example = "1")
    val confirmadoPorId: Long = 0
)