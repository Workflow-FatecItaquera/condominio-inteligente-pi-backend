package com.example.condominio

import com.example.condominio.mapper.LogMovimentoMapper
import com.example.condominio.model.ModoTransporte
import com.example.condominio.repository.LogMovimentoRepository
import com.example.condominio.service.DispositivoService
import com.example.condominio.service.FalhaNoEnvioMqtt
import com.example.condominio.service.LogMovimentoService
import jakarta.validation.Validator
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.springframework.transaction.support.TransactionTemplate

class PublicacaoMqttTests {

    private fun servico(url: String, habilitado: Boolean = true) = LogMovimentoService(
        mock(LogMovimentoRepository::class.java), mock(LogMovimentoMapper::class.java),
        mock(DispositivoService::class.java), mock(Validator::class.java), mock(TransactionTemplate::class.java),
        habilitado, url, "condominio/+/eventos"
    )

    @Test
    fun brokerPublicoSemAutenticacaoDeixaOEnvioDisponivel() {
        val servico = servico("tcp://broker.hivemq.com:1883")
        assertNull(servico.envioIndisponivel())
        assertEquals(ModoTransporte.MQTT, servico.modoDeEnvio())
    }

    @Test
    fun publicaComQos1SemRetencaoEEsperaOPuback() {
        BrokerMqttDeTeste().use { broker ->
            servico(broker.url).publicarComandoAbertura("esp-1")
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
        val servico = servico(broker.url)
        val semPuback = assertThrows(FalhaNoEnvioMqtt::class.java) { servico.publicarComandoAbertura("esp-1") }
        assertTrue(semPuback.message!!.contains("pode ou não"), semPuback.message)
        broker.close()
        val semBroker = assertThrows(FalhaNoEnvioMqtt::class.java) { servico.publicarComandoAbertura("esp-1") }
        assertTrue(semBroker.message!!.contains("conectar"), semBroker.message)
    }

    @Test
    fun mqttDesligadoNaoConecta() {
        BrokerMqttDeTeste().use { broker ->
            val desligado = servico(broker.url, habilitado = false)
            assertThrows(FalhaNoEnvioMqtt::class.java) { desligado.publicarComandoAbertura("esp-1") }
            assertTrue(broker.publicacoes.isEmpty())
            assertNotNull(desligado.envioIndisponivel())
            assertEquals(ModoTransporte.DESATIVADO, desligado.modoDeEnvio())
        }
    }
}
