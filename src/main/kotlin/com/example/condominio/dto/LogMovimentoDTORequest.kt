package com.example.condominio.dto

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.time.LocalDateTime

data class LogMovimentoDTORequest(
    @field:NotBlank(message = "O campo deviceId precisa ser preenchido")
    @field:Size(max = 50)
    val deviceId: String = "",

    @field:NotBlank(message = "O campo eventType precisa ser preenchido")
    @field:Size(max = 50)
    val eventType: String = "",

    @field:NotBlank(message = "O campo sensor precisa ser preenchido")
    @field:Size(max = 30)
    val sensor: String = "",

    @field:NotBlank(message = "O campo macAddress precisa ser preenchido")
    @field:Size(max = 30)
    val macAddress: String = "",

    @field:NotBlank(message = "O campo ipAddress precisa ser preenchido")
    @field:Size(max = 50)
    val ipAddress: String = "",

    @field:NotNull(message = "O campo timestamp precisa ser informado")
    val timestamp: LocalDateTime = LocalDateTime.now(),

    val cameraTriggered: Boolean = false
)