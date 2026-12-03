package com.example.condominio.mqtt

import com.example.condominio.dto.LogMovimentoDTORequest
import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import jakarta.validation.Validator
import org.springframework.stereotype.Component
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle

/** Mensagem recusada. O motivo vai para o log e para o diagnóstico; o conteúdo recebido não. */
class MensagemInvalida(motivo: String) : RuntimeException(motivo)

/**
 * Confere o protocolo do firmware antes de qualquer gravação. O broker pode receber mensagens
 * de qualquer pessoa, então nada é convertido por aproximação.
 */
@Component
class LeitorDeEvento(private val validador: Validator) {

    private val conversor = ObjectMapper().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
    private val topico = Regex("^condominio/([A-Za-z0-9_-]{3,50})/eventos$")
    private val formatoHora = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss").withResolverStyle(ResolverStyle.STRICT)

    fun ler(nomeDoTopico: String, corpo: ByteArray): LogMovimentoDTORequest {
        if (corpo.size > TAMANHO_MAXIMO) throw MensagemInvalida("mensagem maior que $TAMANHO_MAXIMO bytes")
        val doTopico = topico.find(nomeDoTopico)?.groupValues?.get(1) ?: throw MensagemInvalida("tópico fora do padrão")
        val raiz = try {
            conversor.readTree(corpo)
        } catch (e: java.io.IOException) {
            throw MensagemInvalida("conteúdo não é JSON")
        }
        if (raiz == null || !raiz.isObject) throw MensagemInvalida("conteúdo não é um objeto JSON")
        val evento = LogMovimentoDTORequest(
            deviceId = texto(raiz, "deviceId"),
            eventType = texto(raiz, "eventType"),
            sensor = texto(raiz, "sensor"),
            macAddress = texto(raiz, "macAddress"),
            ipAddress = texto(raiz, "ipAddress"),
            timestamp = horario(raiz.get("timestamp")),
            cameraTriggered = logico(raiz.get("cameraTriggered"))
        )
        validador.validate(evento).firstOrNull()?.let { throw MensagemInvalida(it.message) }
        if (evento.deviceId != doTopico) throw MensagemInvalida("deviceId diferente do identificador do tópico")
        return evento
    }

    private fun texto(raiz: JsonNode, campo: String): String =
        raiz.get(campo)?.takeIf { it.isTextual }?.asText() ?: throw MensagemInvalida("campo $campo ausente ou não textual")

    private fun horario(no: JsonNode?): LocalDateTime? {
        if (no == null || no.isNull) return null
        if (!no.isTextual) throw MensagemInvalida("timestamp não textual")
        if (no.asText() == HORARIO_INDISPONIVEL) return null
        return try {
            LocalDateTime.parse(no.asText(), formatoHora)
        } catch (e: DateTimeParseException) {
            throw MensagemInvalida("timestamp em formato desconhecido")
        }
    }

    private fun logico(no: JsonNode?): Boolean {
        if (no == null || no.isNull) return false
        if (!no.isBoolean) throw MensagemInvalida("cameraTriggered não é verdadeiro/falso")
        return no.asBoolean()
    }

    companion object {
        const val TAMANHO_MAXIMO = 1024
        const val HORARIO_INDISPONIVEL = "HORARIO_INDISPONIVEL"
    }
}
