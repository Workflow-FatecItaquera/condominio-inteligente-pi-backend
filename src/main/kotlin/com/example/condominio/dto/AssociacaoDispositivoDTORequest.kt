package com.example.condominio.dto

import com.example.condominio.model.Dispositivo
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size

data class AssociacaoDispositivoDTORequest(
    /** O mesmo DEVICE_ID gravado no programa do Arduino. */
    @field:NotBlank(message = "Informe o identificador do equipamento.")
    @field:Pattern(regexp = Dispositivo.FORMATO_DEVICE_ID, message = Dispositivo.DEVICE_ID_INVALIDO)
    val identificadorExterno: String = "",

    @field:Size(max = 100, message = "O nome aceita até 100 caracteres.")
    val nome: String? = null,

    @field:Size(max = 150, message = "A localização aceita até 150 caracteres.")
    val localizacao: String? = null
)
