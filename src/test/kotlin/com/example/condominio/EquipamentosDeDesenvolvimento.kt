package com.example.condominio

import com.example.condominio.mqtt.BrokerMqttDeTeste
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.concurrent.thread

const val DEVICE_FISICO = "condominio-esp32-01"
const val DEVICE_WOKWI = "condominio-esp32-wk"

/** Como o backend de desenvolvimento trata o MQTT. Broker público só quando informado, e nele comandos são recusados. */
class ModoMqttDeDesenvolvimento(val argumentos: List<String>, val descricao: String, val broker: BrokerMqttDeTeste?) {

    companion object {
        fun doAmbiente(ler: (String) -> String? = System::getenv): ModoMqttDeDesenvolvimento {
            fun variavel(nome: String) = ler(nome)?.trim().orEmpty()
            return when (val modo = variavel("LUMEN_DEV_MQTT").lowercase()) {
                "" -> ModoMqttDeDesenvolvimento(
                    listOf("--app.mqtt.enabled=false", "--app.iot.comandos.transporte=SIMULADO"),
                    "MQTT desligado. Abertura em modo SIMULADO: nada é enviado a equipamentos.", null
                )
                "local" -> {
                    val broker = BrokerMqttDeTeste()
                    ModoMqttDeDesenvolvimento(
                        argumentos(broker.url, "", "", isolado = true, topico = ""),
                        "MQTT local isolado em ${broker.url}, com equipamentos SIMULADOS neste processo.", broker
                    )
                }
                "externo" -> {
                    val url = variavel("LUMEN_MQTT_URL")
                    require(url.isNotEmpty()) { "Preencha app.mqtt.broker-url (por exemplo ssl://seu-broker:8883)" }
                    val usuario = variavel("LUMEN_MQTT_USUARIO")
                    val senha = ler("LUMEN_MQTT_SENHA").orEmpty()
                    val isolado = variavel("LUMEN_MQTT_ISOLADO").toBoolean()
                    // Escutar um broker aberto é permitido; quem recusa comandos nele é a PoliticaDeBroker.
                    ModoMqttDeDesenvolvimento(
                        argumentos(url, usuario, senha, isolado, variavel("LUMEN_MQTT_TOPICO")),
                        "MQTT em broker externo configurado para a demonstração. " +
                            "Confira GET /admin/dispositivos/diagnostico.", null
                    )
                }
                else -> error("LUMEN_DEV_MQTT deve ser 'local' ou 'externo', não '$modo'")
            }
        }

        private fun argumentos(url: String, usuario: String, senha: String, isolado: Boolean, topico: String) = listOf(
            "--app.mqtt.enabled=true", "--app.mqtt.broker-url=$url", "--app.mqtt.username=$usuario",
            "--app.mqtt.password=$senha", "--app.mqtt.broker-isolado=$isolado",
            // Em broker público, o tópico restringe a escuta ao equipamento do grupo.
            "--app.mqtt.topic-events=" + topico.ifEmpty { "condominio/+/eventos" },
            "--app.iot.comandos.transporte=MQTT"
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
