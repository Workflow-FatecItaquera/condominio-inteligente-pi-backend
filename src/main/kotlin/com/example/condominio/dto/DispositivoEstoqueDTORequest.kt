package com.example.condominio.dto

import com.example.condominio.model.Dispositivo
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

/** Registro feito pela plataforma: é o que torna um equipamento autorizado a ser ativado. */
data class DispositivoEstoqueDTORequest(
    @field:NotBlank @field:Pattern(regexp = Dispositivo.FORMATO_DEVICE_ID, message = Dispositivo.DEVICE_ID_INVALIDO)
    val identificadorExterno: String,

    @field:NotBlank @field:Size(max = 60)
    val numeroSerie: String,

    @field:Size(min = 8, max = 72, message = Dispositivo.CODIGO_INVALIDO)
    val codigoAtivacao: String,

    @field:Size(max = 100)
    val nome: String? = null
)
