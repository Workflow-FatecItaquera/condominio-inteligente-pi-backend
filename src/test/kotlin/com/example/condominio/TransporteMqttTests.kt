package com.example.condominio

import com.example.condominio.mqtt.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/** Publicação real do Paho contra o broker mínimo em 127.0.0.1. */
class TransporteMqttTests {

    private fun config(url: String, habilitado: Boolean = true, usuario: String = "", senha: String = "") =
        ConfiguracaoMqtt(habilitado, url, usuario, senha, "", "condominio/+/eventos")

    @Test
    fun brokerPublicoSemAutenticacaoAceitaOComando() {
        assertNull(TransporteMqtt(config("tcp://broker.hivemq.com:1883"), 3_000).indisponibilidade())
    }

    @Test
    fun publicaComQos1SemRetencaoEEsperaOPuback() {
        BrokerMqttDeTeste().use { broker ->
            TransporteMqtt(config(broker.url), 3_000).publicar("condominio/esp-1/comandos", """{"command":"OPEN"}""")
            val publicacao = broker.publicacoes.single()
            assertEquals("condominio/esp-1/comandos", publicacao.topico)
            assertEquals("""{"command":"OPEN"}""", publicacao.corpo)
            assertEquals(1, publicacao.qos)
            assertFalse(publicacao.retida)
        }
    }

    @Test
    fun falhasDeComunicacaoSaoPropagadas() {
        val broker = BrokerMqttDeTeste()
        broker.confirmarPublicacoes = false
        val transporte = TransporteMqtt(config(broker.url), 1_500)
        val semPuback = assertThrows(FalhaNoTransporte::class.java) { transporte.publicar("condominio/esp-1/comandos", "OPEN") }
        assertTrue(semPuback.message!!.contains("pode ou não"), semPuback.message)
        broker.close()
        val semBroker = assertThrows(FalhaNoTransporte::class.java) { transporte.publicar("condominio/esp-1/comandos", "OPEN") }
        assertTrue(semBroker.message!!.contains("conectar"), semBroker.message)
    }

    @Test
    fun mqttDesligadoNaoConecta() {
        BrokerMqttDeTeste().use { broker ->
            val desligado = TransporteMqtt(config(broker.url, habilitado = false), 1_000)
            assertThrows(FalhaNoTransporte::class.java) { desligado.publicar("condominio/esp-1/comandos", "OPEN") }
            assertTrue(broker.publicacoes.isEmpty())
        }
        assertNotNull(TransporteDesativado().indisponibilidade())
        assertNull(TransporteSimulado().indisponibilidade())
    }
}
