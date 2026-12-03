package com.example.condominio

import com.example.condominio.model.PapelCondominio.PORTARIA
import com.example.condominio.model.PapelCondominio.SINDICO
import com.example.condominio.mqtt.BrokerMqttDeTeste
import com.example.condominio.mqtt.ListenerMqtt
import com.example.condominio.repository.LogMovimentoRepository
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
import java.util.UUID
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * O listener real (cliente Paho) contra um broker mínimo em 127.0.0.1. Prova a integração do
 * backend; não substitui o teste com o equipamento nem com o broker usado na demonstração.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:listener-mqtt;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "app.mqtt.enabled=true",
    "app.mqtt.broker-isolado=true",
    "app.iot.comandos.transporte=MQTT"
])
@DirtiesContext
class ListenerMqttTests : ApoioDeTeste() {

    @Autowired private lateinit var listener: ListenerMqtt
    @Autowired private lateinit var logs: LogMovimentoRepository

    companion object {
        private val broker = BrokerMqttDeTeste()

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

    private fun publicar(topico: String, corpo: String) {
        val cliente = MqttClient(broker.url, "esp-simulado", MemoryPersistence())
        cliente.connect()
        cliente.publish(topico, MqttMessage(corpo.toByteArray()).apply { qos = 0 })
        cliente.disconnect()
        cliente.close()
    }

    private fun evento(deviceId: String) =
        """{"deviceId":"$deviceId","eventType":"MOTION_DETECTED","sensor":"PIR","macAddress":"AA:BB:CC:00:11:22",""" +
            """"ipAddress":"INDISPONIVEL","timestamp":"HORARIO_INDISPONIVEL","cameraTriggered":true}"""

    @Test
    fun recebeDoisEquipamentosRecusaLixoEReassinaAposQueda() {
        val topicoQualquer = "condominio/qualquer/eventos"
        esperar("assinatura inicial") { broker.assinantes(topicoQualquer) == 1 && listener.situacao().inscrito }

        publicar("condominio/esp-fisico/eventos", evento("esp-fisico"))
        publicar("condominio/esp-virtual/eventos", evento("esp-virtual"))
        publicar("condominio/esp-fisico/eventos", "isto não é JSON")
        esperar("três mensagens") { listener.situacao().mensagensRecebidas == 3L }
        esperar("gravação") { logs.count() == 2L }
        assertEquals(1, listener.situacao().mensagensRecusadas)
        assertEquals(setOf("esp-fisico", "esp-virtual"), logs.findAll().map { it.deviceId }.toSet())

        broker.derrubarConexoes()
        esperar("nova assinatura") { broker.assinantes(topicoQualquer) == 1 && listener.situacao().inscrito }
        publicar("condominio/esp-virtual/eventos", evento("esp-virtual"))
        esperar("evento após reconexão") { logs.count() == 3L }

        // Ida e volta: a portaria comanda e o equipamento simulado recebe no próprio tópico.
        val admin = administrador()
        val a = condominio("Listener A", "73000000000101")
        val sindico = membro("sindico-mqtt", a, SINDICO)
        val porteiro = membro("porteiro-mqtt", a, PORTARIA)
        val codigo = UUID.randomUUID().toString()
        // O equipamento já era conhecido como pendente: o registro aproveita o mesmo cadastro.
        criado("/admin/dispositivos", admin,
            """{"identificadorExterno":"esp-virtual","numeroSerie":"SN-V","codigoAtivacao":"$codigo"}""")
        val ativado = chamar("POST", "/api/condominios/${a.id}/dispositivos/ativar", sindico,
            """{"identificadorExterno":"esp-virtual","codigoAtivacao":"$codigo"}""")
        assertEquals(200, ativado.status, ativado.corpo)

        val recebido = LinkedBlockingQueue<String>()
        val equipamento = MqttClient(broker.url, "esp-virtual-assinante", MemoryPersistence())
        equipamento.connect()
        equipamento.subscribe("condominio/esp-virtual/comandos") { _, m -> recebido.add(m.payload.decodeToString()) }
        val comando = chamar("POST",
            "/api/condominios/${a.id}/dispositivos/${ativado.json["id"].asLong()}/comandos", porteiro)
        assertEquals(201, comando.status, comando.corpo)
        assertEquals("""{"command":"OPEN"}""", recebido.poll(10, TimeUnit.SECONDS))
        equipamento.disconnect()
        equipamento.close()

        val diagnostico = ler("/admin/dispositivos/diagnostico", admin)["recebimento"]
        assertTrue(diagnostico["conectado"].asBoolean())
        assertEquals(broker.url, diagnostico["broker"].asText())
        assertTrue(ler("/admin/dispositivos/diagnostico", admin)["envio"]["disponivel"].asBoolean())
        assertEquals(403, status("GET", "/admin/dispositivos/diagnostico", pessoa("curioso")))
    }
}
