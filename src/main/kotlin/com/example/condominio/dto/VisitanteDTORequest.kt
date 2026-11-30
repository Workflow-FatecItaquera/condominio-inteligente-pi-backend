package com.example.condominio.dto

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.PastOrPresent
import jakarta.validation.constraints.Size
import java.time.LocalDateTime

data class VisitanteDTORequest(
    @NotBlank(message = "O campo nome precisa ser preenchido")
    @Size(min = 3, max = 100)
    @Schema(example = "João Pereira")
    val nome: String = "",

    @Schema(example = "true")
    val visitaAutorizada: Boolean = false,

    @PastOrPresent
    @Schema(example = "2026-11-27T19:00:00")
    val ultimaVisita: LocalDateTime? = null,

    @NotBlank(message = "O campo documento precisa ser preenchido")
    @Size(min = 5, max = 20)
    @Schema(example = "123456789")
    val documento: String = "",

    @Size(min = 8, max = 20)
    @Schema(example = "11977776666")
    val telefone: String? = null,

    @Size(max = 100)
    @Email
    @Schema(example = "joao@email.com")
    val email: String? = null,

    @Size(max = 255)
    @Schema(example = "https://exemplo.com/joao.png")
    val foto: String? = null,

    @Schema(example = "true")
    val active: Boolean = true,

    @Schema(example = "2026-11-20T09:00:00")
    val dataRegistro: LocalDateTime = LocalDateTime.now()
)