package com.example.condominio.dto

import java.time.LocalDateTime

data class LogMovimentoDTOResponse(
    val id: Long,
    val deviceId: String,
    val eventType: String,
    val sensor: String,
    val macAddress: String,
    val ipAddress: String,
    val timestamp: LocalDateTime?,
    val cameraTriggered: Boolean,
    val receivedAt: LocalDateTime
)
