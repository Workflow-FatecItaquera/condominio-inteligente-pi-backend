package com.example.condominio.dto

import com.example.condominio.model.Dispositivo
import jakarta.validation.constraints.Size

data class LiberacaoDTORequest(
    @field:Size(min = 8, max = 72, message = Dispositivo.CODIGO_INVALIDO)
    val codigoAtivacao: String
)
