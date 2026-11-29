package com.example.condominio.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.Future
import jakarta.validation.constraints.FutureOrPresent
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size
import java.time.LocalDateTime

data class ReservaDTORequest(
    @Positive(message = "O campo usuarioId precisa ser informado")
    @Schema(example = "1")
    val usuarioId: Long = 0,

    @Positive(message = "O campo areaComumId precisa ser informado")
    @Schema(example = "1")
    val areaComumId: Long = 0,

    @FutureOrPresent
    @Schema(example = "2027-01-15T14:00:00")
    val inicio: LocalDateTime = LocalDateTime.now(),

    @Future
    @Schema(example = "2027-01-15T18:00:00")
    val fim: LocalDateTime = LocalDateTime.now(),
    @NotBlank(message = "O campo motivo precisa ser informado")
    
    @Size(max = 30, message = "O campo motivo deve ter no máximo 30 caracteres")
    @Schema(example = "Aniversário")
    val motivo: String = "",

    @Schema(example = "true")
    val active: Boolean = true,
    
    @Size(max = 30, message = "O campo recorrência precisa ser informado")
    @Schema(example = "NENHUMA")
    val recorrencia: String = "",

)