package com.example.condominio.mapper

import com.example.condominio.dto.LogMovimentoDTORequest
import com.example.condominio.dto.LogMovimentoDTOResponse
import com.example.condominio.model.LogMovimento
import org.springframework.stereotype.Component
import java.time.LocalDateTime

@Component
class LogMovimentoMapper {

    fun toModel(message: LogMovimentoDTORequest): LogMovimento {
        return LogMovimento(
            deviceId = message.deviceId,
            eventType = message.eventType,
            sensor = message.sensor,
            macAddress = message.macAddress,
            ipAddress = message.ipAddress,
            timestamp = message.timestamp,
            cameraTriggered = message.cameraTriggered,
            receivedAt = LocalDateTime.now()
        )
    }

    fun toResponse(entity: LogMovimento): LogMovimentoDTOResponse {
        return LogMovimentoDTOResponse(
            id = entity.id!!,
            deviceId = entity.deviceId,
            eventType = entity.eventType,
            sensor = entity.sensor,
            macAddress = entity.macAddress,
            ipAddress = entity.ipAddress,
            timestamp = entity.timestamp,
            cameraTriggered = entity.cameraTriggered,
            receivedAt = entity.receivedAt
        )
    }
}