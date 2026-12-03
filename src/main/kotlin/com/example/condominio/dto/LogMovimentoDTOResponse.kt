package com.example.condominio.dto

import java.time.LocalDateTime

/** Formato da consulta administrativa já existente. As telas do condomínio usam EventoDispositivoDTOResponse. */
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
