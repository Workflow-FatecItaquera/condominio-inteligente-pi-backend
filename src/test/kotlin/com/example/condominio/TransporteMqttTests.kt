package com.example.condominio

import com.example.condominio.mqtt.*
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

/** Regra de proteção do broker e publicação real do Paho contra o broker mínimo em 127.0.0.1. */
class TransporteMqttTests {

    private fun config(url: String, habilitado: Boolean = true, usuario: String = "", senha: String = "") =
        ConfiguracaoMqtt(habilitado, url, usuario, senha, "", "condominio/+/eventos")

    @Test
    fun brokerPublicoOuAbertoNaoRecebeComandos() {
        fun bloqueado(url: String, credenciais: Boolean = true, isolado: Boolean = true) =
            PoliticaDeBroker.bloqueio(url, credenciais, isolado) != null
        // Público: nem com TLS, credenciais ou declaração de isolamento.
        assertTrue(bloqueado("tcp://broker.hivemq.com:1883"))
        assertTrue(bloqueado("ssl://BROKER.HIVEMQ.COM.:8883"))
        assertTrue(bloqueado("ssl://test.mosquitto.org:8883"))
        assertTrue(bloqueado("endereço qualquer"))
        // Fora da rede local: só com TLS e credenciais.
        assertTrue(bloqueado("tcp://broker.exemplo.test:1883"))
        assertTrue(bloqueado("ssl://broker.exemplo.test:8883", credenciais = false))
        assertTrue(bloqueado("tcp://10.exemplo.test:1883"), "nome que só parece endereço privado")
        assertFalse(bloqueado("ssl://broker.exemplo.test:8883", isolado = false))
        // Rede local sem TLS: só quando declarada isolada.
        for (url in listOf("tcp://127.0.0.1:1883", "tcp://localhost:1883", "tcp://192.168.0.10:1883",
            "tcp://172.20.1.2:1883", "tcp://10.0.0.5:1883", "tcp://servidor.local:1883")) {
            assertFalse(bloqueado(url), url)
            assertTrue(bloqueado(url, isolado = false), url)
        }
        assertTrue(bloqueado("tcp://172.40.1.2:1883"))
    }

    @Test
    fun publicaComQos1SemRetencaoEEsperaOPuback() {
        BrokerMqttDeTeste().use { broker ->
            TransporteMqtt(config(broker.url), true, 3_000).publicar("condominio/esp-1/comandos", """{"command":"OPEN"}""")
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
        val transporte = TransporteMqtt(config(broker.url), true, 1_500)
        val semPuback = assertThrows(FalhaNoTransporte::class.java) { transporte.publicar("condominio/esp-1/comandos", "OPEN") }
        assertTrue(semPuback.message!!.contains("pode ou não"), semPuback.message)
        broker.close()
        val semBroker = assertThrows(FalhaNoTransporte::class.java) { transporte.publicar("condominio/esp-1/comandos", "OPEN") }
        assertTrue(semBroker.message!!.contains("conectar"), semBroker.message)
    }

    @Test
    fun bloqueioImpedeAConexao() {
        BrokerMqttDeTeste().use { broker ->
            val naoDeclarado = TransporteMqtt(config(broker.url), false, 1_000)
            assertThrows(FalhaNoTransporte::class.java) { naoDeclarado.publicar("condominio/esp-1/comandos", "OPEN") }
            val desligado = TransporteMqtt(config(broker.url, habilitado = false), true, 1_000)
            assertThrows(FalhaNoTransporte::class.java) { desligado.publicar("condominio/esp-1/comandos", "OPEN") }
            assertTrue(broker.publicacoes.isEmpty())
        }
        assertNotNull(TransporteDesativado().indisponibilidade())
        assertNull(TransporteSimulado().indisponibilidade())
    }
}
