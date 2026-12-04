package com.example.condominio

import com.example.condominio.model.LogMovimento
import com.example.condominio.model.PapelCondominio
import com.example.condominio.repository.DispositivoRepository
import com.example.condominio.repository.LogMovimentoRepository
import com.example.condominio.service.LogMovimentoService
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.doThrow
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.dao.DataAccessResourceFailureException
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:transacao-evento;MODE=MySQL;DB_CLOSE_DELAY=-1"
])
class TransacaoDoEventoTests : ApoioDeTeste() {

    @Autowired private lateinit var eventos: LogMovimentoService
    @Autowired private lateinit var dispositivos: DispositivoRepository
    @MockitoSpyBean private lateinit var movimentos: LogMovimentoRepository

    private fun corpo() = ("""{"deviceId":"esp-transacao","eventType":"MOTION_DETECTED","sensor":"PIR","macAddress":"AA:BB",""" +
        """"ipAddress":"INDISPONIVEL","timestamp":"2026-12-04T10:00:00","cameraTriggered":true}""").toByteArray()

    @Test
    fun falhaAoGravarOEventoNaoAdiantaOUltimoContato() {
        val local = condominio("Transação", "72000000000401")
        val sindico = membro("sindico-tx", local, PapelCondominio.SINDICO)
        criado("/api/condominios/${local.id}/dispositivos", sindico, """{"identificadorExterno":"esp-transacao"}""")
        eventos.processarMensagem("condominio/esp-transacao/eventos", corpo(), false)
        val antes = dispositivos.findByIdentificadorExterno("esp-transacao")!!.ultimoContatoEm
        assertNotNull(antes)

        Thread.sleep(20)
        doThrow(DataAccessResourceFailureException("falha induzida")).`when`(movimentos).save(any(LogMovimento::class.java))
        assertThrows(DataAccessResourceFailureException::class.java) {
            eventos.processarMensagem("condominio/esp-transacao/eventos", corpo(), false)
        }
        assertEquals(antes, dispositivos.findByIdentificadorExterno("esp-transacao")!!.ultimoContatoEm)
    }
}
