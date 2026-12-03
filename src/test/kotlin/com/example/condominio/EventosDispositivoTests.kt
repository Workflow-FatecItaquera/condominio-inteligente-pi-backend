package com.example.condominio

import com.example.condominio.model.PapelCondominio.MORADOR
import com.example.condominio.model.PapelCondominio.PORTARIA
import com.example.condominio.model.PapelCondominio.SINDICO
import com.example.condominio.model.StatusAtivacao
import com.example.condominio.mqtt.MensagemInvalida
import com.example.condominio.repository.DispositivoRepository
import com.example.condominio.repository.LogMovimentoRepository
import com.example.condominio.service.LogMovimentoService
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** Mensagens no formato do firmware entregues direto ao service, sem broker. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:eventos-dispositivos;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "app.iot.limite-pendentes=2"
])
class EventosDispositivoTests : ApoioDeTeste() {

    @Autowired private lateinit var service: LogMovimentoService
    @Autowired private lateinit var logs: LogMovimentoRepository
    @Autowired private lateinit var dispositivos: DispositivoRepository

    private fun payload(
        deviceId: String, timestamp: String = "2026-12-03T16:39:25", extra: String = "", camera: Boolean = true
    ) = """{"deviceId":"$deviceId","eventType":"MOTION_DETECTED","sensor":"PIR","macAddress":"AA:BB:CC:00:11:22",""" +
        """"ipAddress":"10.10.0.2","timestamp":"$timestamp","cameraTriggered":$camera$extra}"""

    private fun receber(deviceId: String, corpo: String = payload(deviceId), retida: Boolean = false) =
        service.processarMensagem("condominio/$deviceId/eventos", corpo.toByteArray(), retida)

    private fun ativar(admin: Pessoa, sindico: Pessoa, condominioId: Long, deviceId: String): Long {
        val codigo = UUID.randomUUID().toString()
        val existente = dispositivos.findByIdentificadorExterno(deviceId)?.id
        val estoque = chamar("POST", "/admin/dispositivos", admin,
            """{"identificadorExterno":"$deviceId","numeroSerie":"SN-$deviceId","codigoAtivacao":"$codigo"}""")
        assertEquals(201, estoque.status, estoque.corpo)
        existente?.let { assertEquals(it, estoque.json["id"].asLong(), "o pendente é aproveitado") }
        val ativado = chamar("POST", "/api/condominios/$condominioId/dispositivos/ativar", sindico,
            """{"identificadorExterno":"$deviceId","codigoAtivacao":"$codigo"}""")
        assertEquals(200, ativado.status, ativado.corpo)
        return ativado.json["id"].asLong()
    }

    @Test
    fun eventosSaoGravadosAtribuidosEIsolados() {
        val a = condominio("Eventos A", "71000000000101")
        val b = condominio("Eventos B", "71000000000102")
        val admin = administrador()
        val sindicoA = membro("sindico-ev-a", a, SINDICO)
        val porteiroA = membro("porteiro-ev-a", a, PORTARIA)
        val moradorA = membro("morador-ev-a", a, MORADOR, unidade(a, 101))
        val sindicoB = membro("sindico-ev-b", b, SINDICO)
        val porteiroB = membro("porteiro-ev-b", b, PORTARIA)

        // Desconhecido: guardado e pendente, sem condomínio, mesmo que a mensagem diga qual quer.
        val desconhecido = receber("esp-novo", payload("esp-novo", extra = ""","condominioId":${a.id}"""))!!
        assertNull(desconhecido.condominio)
        val pendente = dispositivos.findByIdentificadorExterno("esp-novo")!!
        assertEquals(StatusAtivacao.PENDENTE, pendente.statusAtivacao)
        assertEquals("AA:BB:CC:00:11:22", pendente.macAddress)
        assertNotNull(pendente.ultimoContatoEm)
        assertTrue(ids("/api/condominios/${a.id}/eventos-dispositivos", porteiroA).isEmpty())

        val idA = ativar(admin, sindicoA, a.id!!, "esp-novo")
        val idB = ativar(admin, sindicoB, b.id!!, "esp-de-b")
        val baseA = "/api/condominios/${a.id}/dispositivos/$idA"
        val baseB = "/api/condominios/${b.id}/dispositivos/$idB"
        assertEquals(204, status("GET", "$baseA/ultimo-movimento", porteiroA))

        val primeiro = receber("esp-novo")!!
        val semRelogio = receber("esp-novo", payload("esp-novo", "HORARIO_INDISPONIVEL"))!!
        val deB = receber("esp-de-b")!!
        assertEquals(a.id, primeiro.condominio?.id)
        assertEquals(b.id, deB.condominio?.id)
        assertNull(semRelogio.timestamp, "horário indisponível não é inventado")

        // O mais recente é o último recebido, ainda que sem horário do equipamento.
        val ultimo = ler("$baseA/ultimo-movimento", porteiroA)
        assertEquals(semRelogio.id, ultimo["id"].asLong())
        assertTrue(ultimo["timestamp"].isNull)
        assertTrue(ultimo["ocorridoEm"].isNull)
        assertFalse(ultimo["horarioDisponivel"].asBoolean())
        assertFalse(ultimo["imagemReal"].asBoolean())
        val recebido = Instant.parse(ultimo["receivedAt"].asText())
        assertTrue(Duration.between(recebido, Instant.now()).abs() < Duration.ofMinutes(1))

        val historico = ler("$baseA/eventos", sindicoA)
        assertEquals(2, historico["total"].asInt(), "o evento anterior à ativação não passa para o condomínio")
        val comHora = historico["content"][1]
        assertEquals("2026-12-03T16:39:25", comHora["timestamp"].asText())
        assertEquals("2026-12-03T19:39:25Z", comHora["ocorridoEm"].asText(), "UTC−3 do firmware")
        assertTrue(comHora["cameraTriggered"].asBoolean())
        assertEquals(1, ler("$baseA/eventos?tamanho=1&pagina=1", sindicoA)["content"].size())
        assertEquals(setOf(primeiro.id, semRelogio.id), ids("/api/condominios/${a.id}/eventos-dispositivos", porteiroA))
        assertEquals(setOf(deB.id), ids("$baseB/eventos", porteiroB))
        assertNotNull(dispositivos.findById(idA).orElseThrow().ultimoContatoEm)

        // Isolamento e papéis.
        for (rota in listOf("$baseA/eventos", "$baseA/ultimo-movimento", "/api/condominios/${a.id}/eventos-dispositivos")) {
            assertEquals(403, status("GET", rota, porteiroB), rota)
            assertEquals(403, status("GET", rota, moradorA), rota)
            assertEquals(403, status("GET", rota, admin), rota)
            assertEquals(401, chamar("GET", rota).status, rota)
        }
        assertEquals(404, status("GET", "/api/condominios/${b.id}/dispositivos/$idA/eventos", porteiroB))
        assertEquals(404, status("GET", "/api/condominios/${b.id}/dispositivos/$idA/ultimo-movimento", porteiroB))

        // Desativado: o evento continua guardado, mas já não entra no condomínio.
        assertEquals(200, status("POST", "$baseA/desativar", sindicoA))
        assertNull(receber("esp-novo")!!.condominio)
        assertEquals(2, ler("$baseA/eventos", sindicoA)["total"].asInt())

        // As consultas antigas continuam restritas à plataforma.
        assertEquals(403, status("GET", "/api/dispositivos/esp-novo", sindicoA))
        assertEquals(200, status("GET", "/api/dispositivos/esp-novo", admin))
    }

    @Test
    fun mensagensForaDoProtocoloNaoSaoGravadas() {
        val antes = logs.count()
        fun recusa(topico: String, corpo: String) {
            assertThrows(MensagemInvalida::class.java, { service.processarMensagem(topico, corpo.toByteArray(), false) }, corpo)
        }
        val topico = "condominio/esp-x/eventos"
        recusa(topico, "OPEN")
        recusa(topico, "[1,2]")
        recusa(topico, "")
        recusa(topico, payload("esp-x") + "lixo")
        recusa(topico, payload("outro-id"))
        recusa("condominio/a/b/eventos", payload("esp-x"))
        recusa("condominio/esp-x/comandos", payload("esp-x"))
        recusa(topico, payload("esp-x").replace(""""sensor":"PIR",""", ""))
        recusa(topico, payload("esp-x").replace(""""sensor":"PIR"""", """"sensor":7"""))
        recusa(topico, payload("esp-x").replace("MOTION_DETECTED", "<script>"))
        recusa(topico, payload("esp-x", "03/12/2026 16:39"))
        recusa(topico, payload("esp-x", "2026-02-30T10:00:00"))
        recusa(topico, payload("esp-x").replace(""""cameraTriggered":true""", """"cameraTriggered":"sim""""))
        recusa(topico, payload("esp-x", extra = ""","lixo":"${"x".repeat(1100)}""""))
        assertNull(receber("esp-x", retida = true), "mensagem retida é ignorada")
        assertEquals(antes, logs.count())
        assertNull(dispositivos.findByIdentificadorExterno("esp-x"), "mensagem recusada não cria equipamento")
    }

    @Test
    fun equipamentosDesconhecidosTemTeto() {
        try {
            for (n in 1..4) assertNotNull(receber("intruso-$n"), "o evento é guardado de qualquer forma")
            assertEquals(2, dispositivos.countByStatusAtivacao(StatusAtivacao.PENDENTE))
        } finally {
            // O banco H2 é compartilhado pelos testes desta classe: o teto não pode ficar ocupado.
            logs.deleteAll()
            dispositivos.deleteAll(dispositivos.findAllByStatusAtivacaoOrderByIdentificadorExterno(StatusAtivacao.PENDENTE))
        }
    }
}
