package com.example.condominio.mapper

import com.example.condominio.dto.EventoDispositivoDTOResponse
import com.example.condominio.dto.LogMovimentoDTORequest
import com.example.condominio.dto.LogMovimentoDTOResponse
import com.example.condominio.dto.PaginaDTOResponse
import com.example.condominio.model.Condominio
import com.example.condominio.model.Dispositivo
import com.example.condominio.model.LogMovimento
import com.example.condominio.mqtt.RelogioDosDispositivos
import org.springframework.data.domain.Page
import org.springframework.stereotype.Component
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Component
class LogMovimentoMapper(private val relogio: RelogioDosDispositivos) {

    private val horaLocal = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

    fun toModel(
        message: LogMovimentoDTORequest, receivedAt: LocalDateTime, dispositivo: Dispositivo?, condominio: Condominio?
    ) = LogMovimento(
        deviceId = message.deviceId,
        eventType = message.eventType,
        sensor = message.sensor,
        macAddress = message.macAddress,
        ipAddress = message.ipAddress,
        timestamp = message.timestamp,
        cameraTriggered = message.cameraTriggered,
        receivedAt = receivedAt,
        dispositivo = dispositivo,
        condominio = condominio
    )

    fun toResponse(entity: LogMovimento) = LogMovimentoDTOResponse(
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

    fun toEvento(entity: LogMovimento) = EventoDispositivoDTOResponse(
        id = entity.id!!,
        dispositivoId = entity.dispositivo?.id,
        deviceId = entity.deviceId,
        nomeDispositivo = entity.dispositivo?.nome ?: entity.deviceId,
        eventType = entity.eventType,
        sensor = entity.sensor,
        macAddress = entity.macAddress,
        ipAddress = entity.ipAddress,
        timestamp = entity.timestamp?.format(horaLocal),
        ocorridoEm = entity.timestamp?.let(relogio::instante),
        horarioDisponivel = entity.timestamp != null,
        receivedAt = relogio.instante(entity.receivedAt),
        cameraTriggered = entity.cameraTriggered
    )

    fun toPagina(pagina: Page<LogMovimento>) = PaginaDTOResponse(pagina.content.map(::toEvento), pagina.totalElements)
}
