package com.example.condominio

import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.concurrent.thread

const val DEVICE_FISICO = "condominio-esp32-01"
const val DEVICE_WOKWI = "condominio-esp32-wk"

/** Como o backend de desenvolvimento trata o MQTT. Broker público só quando informado. */
class ModoMqttDeDesenvolvimento(val argumentos: List<String>, val descricao: String, val broker: BrokerMqttDeTeste?) {

    companion object {
        fun doAmbiente(ler: (String) -> String? = System::getenv): ModoMqttDeDesenvolvimento {
            fun variavel(nome: String) = ler(nome)?.trim().orEmpty()
            return when (val modo = variavel("LUMEN_DEV_MQTT").lowercase()) {
                "" -> local("Abertura aceita pelo broker local; nenhum equipamento está ligado a ele.", simular = false)
                "local" -> local("Equipamentos SIMULADOS neste processo.", simular = true)
                "externo" -> {
                    val url = variavel("LUMEN_MQTT_URL")
                    require(url.isNotEmpty()) { "Preencha app.mqtt.broker-url (por exemplo tcp://broker.hivemq.com:1883)" }
                    ModoMqttDeDesenvolvimento(
                        argumentos(url, variavel("LUMEN_MQTT_TOPICO")),
                        "MQTT em broker externo configurado para a demonstração. " +
                            "A situação da conexão aparece na central de portaria.", null
                    )
                }
                else -> error("LUMEN_DEV_MQTT deve ser 'local' ou 'externo', não '$modo'")
            }
        }

        private fun local(descricao: String, simular: Boolean): ModoMqttDeDesenvolvimento {
            val broker = BrokerMqttDeTeste()
            return ModoMqttDeDesenvolvimento(
                argumentos(broker.url, topico = ""), "MQTT local em ${broker.url}. $descricao", broker.takeIf { simular }
            )
        }

        private fun argumentos(url: String, topico: String) = listOf(
            "--app.mqtt.enabled=true", "--app.mqtt.broker-url=$url",
            // Em broker público, o tópico restringe a escuta ao equipamento do grupo.
            "--app.mqtt.topic-events=" + topico.ifEmpty { "condominio/+/eventos" }
        )
    }
}

/**
 * Imita o firmware dentro do processo, somente no modo `local`: publica uma movimentação a cada
 * 30 segundos e mostra no console os comandos recebidos. Não é o Wokwi nem o ESP32 físico.
 */
fun iniciarEquipamentosSimulados(broker: BrokerMqttDeTeste) {
    val equipamentos = listOf(DEVICE_FISICO, DEVICE_WOKWI).map { deviceId ->
        val cliente = MqttClient(broker.url, "simulado-$deviceId", MemoryPersistence())
        cliente.connect()
        cliente.subscribe("condominio/$deviceId/comandos") { _, mensagem ->
            val corpo = mensagem.payload.decodeToString()
            if ("OPEN" in corpo) println("[SIMULADO $deviceId] recebeu $corpo: LED verde aceso por 3 s (só no console)")
        }
        deviceId to cliente
    }
    val formato = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
    thread(isDaemon = true, name = "equipamentos-simulados") {
        Thread.sleep(3_000)
        while (true) {
            equipamentos.forEach { (deviceId, cliente) ->
                val agora = LocalDateTime.now(ZoneOffset.ofHours(-3)).format(formato)
                val corpo = """{"deviceId":"$deviceId","eventType":"MOTION_DETECTED","sensor":"PIR",""" +
                    """"macAddress":"00:00:00:00:00:00","ipAddress":"INDISPONIVEL","timestamp":"$agora","cameraTriggered":true}"""
                runCatching { cliente.publish("condominio/$deviceId/eventos", MqttMessage(corpo.toByteArray()).apply { qos = 0 }) }
            }
            Thread.sleep(30_000)
        }
    }
}
