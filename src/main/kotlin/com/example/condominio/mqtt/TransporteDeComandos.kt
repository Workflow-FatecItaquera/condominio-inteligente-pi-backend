package com.example.condominio.mqtt

import com.example.condominio.model.ModoTransporte
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttException
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.slf4j.LoggerFactory

/** Falha ao entregar o comando. A mensagem é escrita para o usuário e não contém dados de conexão. */
class FalhaNoTransporte(motivo: String, causa: Throwable? = null) : RuntimeException(motivo, causa)

interface TransporteDeComandos {
    val modo: ModoTransporte

    /** Motivo pelo qual nenhum comando pode sair agora; nulo quando está disponível. */
    fun indisponibilidade(): String?

    /** Retorna somente quando o destino aceitou a mensagem. @throws FalhaNoTransporte */
    fun publicar(topico: String, corpo: String)
}

/** Padrão: nenhum comando sai do servidor. */
class TransporteDesativado : TransporteDeComandos {
    override val modo = ModoTransporte.DESATIVADO
    override fun indisponibilidade() = "O envio de comandos está desativado neste servidor"
    override fun publicar(topico: String, corpo: String) = throw FalhaNoTransporte(indisponibilidade())
}

/** Demonstração sem equipamento: registra no log do servidor e não abre conexão alguma. */
class TransporteSimulado : TransporteDeComandos {
    private val log = LoggerFactory.getLogger(javaClass)
    override val modo = ModoTransporte.SIMULADO
    override fun indisponibilidade(): String? = null
    override fun publicar(topico: String, corpo: String) {
        log.info("[SIMULADO] comando não enviado a nenhum equipamento: {} {}", topico, corpo)
    }
}

/**
 * O firmware executa qualquer mensagem com OPEN no seu tópico, sem saber quem enviou. Por isso a
 * proteção precisa estar no broker, e o servidor se recusa a comandar através de um broker aberto.
 */
object PoliticaDeBroker {

    private val publicos = listOf(
        "broker.hivemq.com", "broker.mqttdashboard.com", "test.mosquitto.org", "broker.emqx.io",
        "mqtt.eclipseprojects.io", "public.mqtthq.com"
    )
    private val redeLocal = Regex(
        "^(localhost|\\[?::1]?|127(\\.\\d{1,3}){3}|10(\\.\\d{1,3}){3}|192\\.168(\\.\\d{1,3}){2}|" +
            "172\\.(1[6-9]|2\\d|3[01])(\\.\\d{1,3}){2}|[a-z0-9-]+\\.local)$"
    )

    fun bloqueio(brokerUrl: String, temCredenciais: Boolean, isolado: Boolean): String? {
        val endereco = runCatching { java.net.URI(brokerUrl) }.getOrNull()
        val host = endereco?.host?.lowercase()?.trimEnd('.') ?: return "Endereço do broker MQTT inválido"
        if (publicos.any { host == it || host.endsWith(".$it") }) {
            return "Comandos são proibidos em broker público: qualquer pessoa poderia abrir o equipamento"
        }
        if (isolado && redeLocal.matches(host)) return null
        if (endereco.scheme?.lowercase() !in setOf("ssl", "wss") || !temCredenciais) {
            return "Comandos exigem broker com TLS e autenticação, ou broker local declarado como isolado"
        }
        return null
    }
}

/** Publica `condominio/{deviceId}/comandos` com QoS 1, sem retenção, e espera o PUBACK. */
class TransporteMqtt(
    private val config: ConfiguracaoMqtt,
    private val isolado: Boolean,
    private val limiteMs: Long
) : TransporteDeComandos {

    private val log = LoggerFactory.getLogger(javaClass)
    override val modo = ModoTransporte.MQTT

    override fun indisponibilidade(): String? =
        if (!config.habilitado) "O MQTT está desligado neste servidor"
        else PoliticaDeBroker.bloqueio(config.brokerUrl, config.temCredenciais, isolado)

    override fun publicar(topico: String, corpo: String) {
        indisponibilidade()?.let { throw FalhaNoTransporte(it) }
        var cliente: MqttAsyncClient? = null
        var etapa = "Não foi possível conectar ao broker MQTT"
        try {
            val novo = MqttAsyncClient(config.brokerUrl, "condominio-backend-cmd-${config.sufixo()}", MemoryPersistence())
            cliente = novo
            novo.connect(config.opcoes(reconectar = false)).waitForCompletion(limiteMs)
            etapa = "O broker não confirmou o recebimento; o comando pode ou não ter sido entregue"
            novo.publish(topico, corpo.toByteArray(), 1, false).waitForCompletion(limiteMs)
            runCatching { novo.disconnect().waitForCompletion(limiteMs) }
        } catch (e: MqttException) {
            log.warn("Falha ao publicar comando no broker {}: {}", config.brokerSemCredenciais, e.message)
            throw FalhaNoTransporte(etapa, e)
        } finally {
            cliente?.let { atual ->
                runCatching { if (atual.isConnected) atual.disconnectForcibly(0, 1_000) }
                runCatching { atual.close(true) }
            }
        }
    }
}
