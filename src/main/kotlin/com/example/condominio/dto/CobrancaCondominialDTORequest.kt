package com.example.condominio.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size
import java.math.BigDecimal
import java.time.LocalDate

data class CobrancaCondominialDTORequest(
    @Positive(message = "O campo apartamentoId precisa ser informado")
    @Schema(example = "1")
    val apartamentoId: Long = 0,

    @NotBlank(message = "O campo competencia precisa ser preenchido")
    @Size(max = 7)
    @Pattern(regexp = "\\d{4}-\\d{2}", message = "A competência deve estar no formato AAAA-MM")
    @Schema(example = "2026-12")
    val competencia: String = "",

    @NotBlank(message = "O campo descricao precisa ser preenchido")
    @Size(max = 255, message = "A descricao deve ter no máximo 255 caracteres")
    @Schema(example = "Taxa condominial de dezembro")
    val descricao: String = "",

    @Positive
    @Schema(example = "450.00")
    val valor: BigDecimal = BigDecimal.ZERO,

    @Schema(example = "2026-12-10")
    val vencimento: LocalDate = LocalDate.now()
)
