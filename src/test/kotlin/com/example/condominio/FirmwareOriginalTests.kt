package com.example.condominio

import com.example.condominio.model.PapelCondominio.PORTARIA
import com.example.condominio.model.PapelCondominio.SINDICO
import com.example.condominio.mqtt.BrokerMqttDeTeste
import com.example.condominio.mqtt.ListenerMqtt
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.annotation.DirtiesContext
import org.springframework.test.context.DynamicPropertyRegistry
import org.springframework.test.context.DynamicPropertySource
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/** Mensagens e comando exatamente como no firmware original, com um broker local sem autenticação. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:firmware-original;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "app.mqtt.enabled=true",
    "app.iot.comandos.transporte=MQTT"
])
@DirtiesContext
class FirmwareOriginalTests : ApoioDeTeste() {

    @Autowired private lateinit var listener: ListenerMqtt

    companion object {
        private val broker = BrokerMqttDeTeste()
        private const val DISPOSITIVO = "condominio-esp32-01"

        @JvmStatic @DynamicPropertySource
        fun propriedades(registro: DynamicPropertyRegistry) {
            registro.add("app.mqtt.broker-url") { broker.url }
        }

        @JvmStatic @AfterAll
        fun encerrar() = broker.close()
    }

    private fun esperar(descricao: String, condicao: () -> Boolean) {
        val limite = System.currentTimeMillis() + 20_000
        while (!condicao()) {
            assertTrue(System.currentTimeMillis() < limite, "tempo esgotado: $descricao")
            Thread.sleep(50)
        }
    }

    @Test
    fun movimentoChegaAoCondominioEAberturaChegaAoEquipamento() {
        val admin = administrador()
        val condominio = condominio("Firmware Original", "74000000000101")
        val sindico = membro("sindico-firmware", condominio, SINDICO)
        val porteiro = membro("porteiro-firmware", condominio, PORTARIA)
        criado("/admin/dispositivos", admin,
            """{"identificadorExterno":"$DISPOSITIVO","numeroSerie":"SN-01","codigoAtivacao":"codigo-ficticio-97"}""")
        val ativado = chamar("POST", "/api/condominios/${condominio.id}/dispositivos/ativar", sindico,
            """{"identificadorExterno":"$DISPOSITIVO","codigoAtivacao":"codigo-ficticio-97"}""")
        assertEquals(200, ativado.status, ativado.corpo)
        val rota = "/api/condominios/${condominio.id}/dispositivos/${ativado.json["id"].asLong()}"

        val recebidos = LinkedBlockingQueue<String>()
        val equipamento = MqttClient(broker.url, "${DISPOSITIVO}-AABBCCDDEEFF", MemoryPersistence())
        equipamento.connect()
        equipamento.subscribe("condominio/$DISPOSITIVO/comandos") { _, m -> recebidos.add(m.payload.decodeToString()) }
        esperar("assinatura do backend") { listener.situacao().inscrito }

        val mensagem = "{\"deviceId\":\"$DISPOSITIVO\",\"eventType\":\"MOTION_DETECTED\",\"sensor\":\"PIR\"," +
            "\"macAddress\":\"AA:BB:CC:DD:EE:FF\",\"ipAddress\":\"192.168.0.10\"," +
            "\"timestamp\":\"2026-12-03T20:15:30\",\"cameraTriggered\":true}"
        equipamento.publish("condominio/$DISPOSITIVO/eventos", MqttMessage(mensagem.toByteArray()).apply { qos = 0 })
        esperar("gravação do evento") { listener.situacao().mensagensRecebidas == 1L }
        esperar("evento no condomínio") { status("GET", "$rota/ultimo-movimento", porteiro) == 200 }
        val ultimo = ler("$rota/ultimo-movimento", porteiro)
        assertEquals("AA:BB:CC:DD:EE:FF", ultimo["macAddress"].asText())
        assertTrue(ultimo["cameraTriggered"].asBoolean())
        assertTrue(ler("$rota/status", porteiro)["podeSolicitarAbertura"].asBoolean())

        val comando = chamar("POST", "$rota/comandos", porteiro)
        assertEquals(201, comando.status, comando.corpo)
        val recebido = recebidos.poll(10, TimeUnit.SECONDS)
        assertEquals("""{"command":"OPEN"}""", recebido)
        assertTrue(recebido!!.indexOf("OPEN") >= 0)
        assertEquals(403, status("POST", "$rota/comandos", sindico))
        equipamento.disconnect()
        equipamento.close()
    }
}
