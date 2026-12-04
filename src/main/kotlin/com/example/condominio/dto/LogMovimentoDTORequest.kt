package com.example.condominio.dto

import com.example.condominio.model.Dispositivo
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.time.LocalDateTime

/** Campos enviados pelo equipamento. `id` e `receivedAt` são sempre produzidos pelo servidor. */
data class LogMovimentoDTORequest(
    @field:NotBlank(message = "O campo deviceId precisa ser preenchido")
    @field:Pattern(regexp = Dispositivo.FORMATO_DEVICE_ID, message = "deviceId em formato inválido")
    val deviceId: String = "",

    @field:NotBlank(message = "O campo eventType precisa ser preenchido")
    @field:Pattern(regexp = "^[A-Z0-9_]{1,50}$", message = "eventType em formato inválido")
    val eventType: String = "",

    @field:NotBlank(message = "O campo sensor precisa ser preenchido")
    @field:Size(max = 30, message = "sensor longo demais")
    val sensor: String = "",

    @field:NotBlank(message = "O campo macAddress precisa ser preenchido")
    @field:Size(max = 30, message = "macAddress longo demais")
    val macAddress: String = "",

    @field:NotBlank(message = "O campo ipAddress precisa ser preenchido")
    @field:Size(max = 50, message = "ipAddress longo demais")
    val ipAddress: String = "",

    /** Nulo quando o equipamento publica HORARIO_INDISPONIVEL. */
    val timestamp: LocalDateTime? = null,

    val cameraTriggered: Boolean = false
)
