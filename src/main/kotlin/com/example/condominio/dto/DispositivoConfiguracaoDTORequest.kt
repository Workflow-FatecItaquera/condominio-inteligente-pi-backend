package com.example.condominio.dto

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size

data class DispositivoConfiguracaoDTORequest(
    @field:NotBlank @field:Size(max = 100)
    val nome: String,

    @field:Size(max = 150)
    val localizacao: String? = null,

    val areaComumId: Long? = null
)
