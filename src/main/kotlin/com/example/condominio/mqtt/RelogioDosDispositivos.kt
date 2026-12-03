package com.example.condominio.mqtt

import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset

/** O firmware envia hora local sem fuso (UTC−3). Toda conversão passa por aqui. */
@Component
class RelogioDosDispositivos(@Value("\${app.iot.fuso-dispositivo:-03:00}") fuso: String) {

    private val deslocamento: ZoneOffset = ZoneOffset.of(fuso)

    fun agora(instante: Instant = Instant.now()): LocalDateTime = LocalDateTime.ofInstant(instante, deslocamento)

    fun instante(horaLocal: LocalDateTime): Instant = horaLocal.toInstant(deslocamento)
}
