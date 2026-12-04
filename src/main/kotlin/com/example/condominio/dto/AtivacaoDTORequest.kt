package com.example.condominio.dto

import com.example.condominio.model.Dispositivo
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class AtivacaoDTORequest(
    @field:NotBlank @field:Pattern(regexp = Dispositivo.FORMATO_DEVICE_ID, message = Dispositivo.DEVICE_ID_INVALIDO)
    val identificadorExterno: String,

    @field:NotBlank @field:Size(max = 72)
    val codigoAtivacao: String,

    @field:Size(max = 100)
    val nome: String? = null,

    @field:Size(max = 150)
    val localizacao: String? = null
)
