package com.example.condominio

import com.example.condominio.model.*
import com.example.condominio.model.PapelCondominio.MORADOR
import com.example.condominio.model.PapelCondominio.PORTARIA
import com.example.condominio.model.PapelCondominio.SINDICO
import com.example.condominio.repository.ComandoDispositivoRepository
import com.example.condominio.repository.DispositivoRepository
import com.example.condominio.repository.VinculoCondominioRepository
import com.example.condominio.service.FalhaNoEnvioMqtt
import com.example.condominio.service.LogMovimentoService
import java.time.Instant
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.doReturn
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:comandos-dispositivos;MODE=MySQL;DB_CLOSE_DELAY=-1"
])
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ComandosDispositivoTests : ApoioDeTeste() {

    /** O service real, com o envio substituído: registra o que sairia e permite bloquear ou falhar. */
    @MockitoSpyBean private lateinit var eventos: LogMovimentoService

    private val publicados = mutableListOf<String>()
    @Volatile private var bloqueio: String? = null
    @Volatile private var falha: String? = null

    @Autowired private lateinit var comandos: ComandoDispositivoRepository
    @Autowired private lateinit var dispositivos: DispositivoRepository
    @Autowired private lateinit var vinculos: VinculoCondominioRepository

    private lateinit var a: Condominio
    private lateinit var b: Condominio
    private lateinit var a101: Apartamento
    private lateinit var b101: Apartamento
    private lateinit var antigoAdmin: Pessoa
    private lateinit var sindicoA: Pessoa
    private lateinit var porteiroA: Pessoa
    private lateinit var moradorA: Pessoa
    private lateinit var sindicoB: Pessoa
    private lateinit var porteiroB: Pessoa
    private var idA = 0L
    private var idB = 0L

    @BeforeAll
    fun preparar() {
        a = condominio("Comandos A", "72000000000101")
        b = condominio("Comandos B", "72000000000102")
        a101 = unidade(a, 101)
        b101 = unidade(b, 101)
        antigoAdmin = contaDeAntigoAdministrador()
        sindicoA = membro("sindico-cmd-a", a, SINDICO)
        porteiroA = membro("porteiro-cmd-a", a, PORTARIA)
        moradorA = membro("morador-cmd-a", a, MORADOR, a101)
        sindicoB = membro("sindico-cmd-b", b, SINDICO)
        porteiroB = membro("porteiro-cmd-b", b, PORTARIA)
        idA = ativar(a, sindicoA, "esp-cmd-a")
        idB = ativar(b, sindicoB, "esp-cmd-b")
    }

    @BeforeEach
    fun limpar() {
        publicados.clear()
        bloqueio = null
        falha = null
        doReturn(ModoTransporte.MQTT).`when`(eventos).modoDeEnvio()
        doAnswer { bloqueio }.`when`(eventos).envioIndisponivel()
        doAnswer { chamada ->
            falha?.let { throw FalhaNoEnvioMqtt(it) }
            publicados.add(chamada.getArgument(0))
        }.`when`(eventos).publicarComandoAbertura(anyString())
    }

    private fun ativar(onde: Condominio, sindico: Pessoa, deviceId: String): Long =
        criado("/api/condominios/${onde.id}/dispositivos", sindico, """{"identificadorExterno":"$deviceId"}""")

    private fun rota(onde: Condominio, id: Long) = "/api/condominios/${onde.id}/dispositivos/$id/comandos"

    private fun visita(onde: Condominio, apartamento: Apartamento, quem: Pessoa): Long {
        val visitante = criado("/api/condominios/${onde.id}/visitantes", quem,
            """{"nome":"Visita ${apartamento.id}","documento":"V-${apartamento.id}-${System.nanoTime()}"}""")
        return criado("/api/condominios/${onde.id}/visitas", quem,
            """{"visitanteId":$visitante,"apartamentoId":${apartamento.id}}""")
    }

    @Test
    fun centralDePortariaRecebeEquipamentoMovimentoESituacao() {
        val corpo = """{"deviceId":"esp-cmd-a","eventType":"MOTION_DETECTED","sensor":"PIR","macAddress":"AA:BB",""" +
            """"ipAddress":"INDISPONIVEL","timestamp":"2026-12-03T10:00:00","cameraTriggered":true}"""
        val evento = eventos.processarMensagem("condominio/esp-cmd-a/eventos", corpo.toByteArray(), false)!!
        val lista = ler("/api/condominios/${a.id}/dispositivos", porteiroA).single { it["id"].asLong() == idA }
        assertEquals(evento.id, lista["ultimoMovimento"]["id"].asLong())
        assertTrue(lista["ultimoMovimento"]["cameraTriggered"].asBoolean())
        assertFalse(lista["ultimoMovimento"]["imagemReal"].asBoolean())
        assertFalse(lista["ultimoContatoEm"].isNull)

        val status = "/api/condominios/${a.id}/dispositivos/$idA/status"
        val paraPorteiro = ler(status, porteiroA)
        assertTrue(paraPorteiro["podeSolicitarAbertura"].asBoolean(), paraPorteiro.toString())
        assertEquals("MQTT", paraPorteiro["modoTransporte"].asText())
        assertEquals("DESCONHECIDA", paraPorteiro["dispositivo"]["conectividade"].asText())
        val paraSindico = ler(status, sindicoA)
        assertFalse(paraSindico["podeSolicitarAbertura"].asBoolean())
        assertFalse(paraSindico["motivoIndisponibilidade"].isNull)
        bloqueio = "O MQTT está desligado neste servidor"
        assertEquals(bloqueio, ler(status, porteiroA)["motivoIndisponibilidade"].asText())
        assertEquals(403, status("GET", status, porteiroB))
        assertEquals(403, status("GET", status, moradorA))
        assertEquals(404, status("GET", "/api/condominios/${b.id}/dispositivos/$idA/status", porteiroB))
        assertTrue(ler("/api/condominios/${b.id}/dispositivos", porteiroB).single()["ultimoMovimento"].isNull)
    }

    private fun liberar(onde: Condominio, visita: Long, porteiro: Pessoa) =
        assertEquals(200, status("POST", "/api/condominios/${onde.id}/visitas/$visita/autorizar", porteiro))

    @Test
    fun soVisitaAutorizadaPelaPortariaAcionaEPedidoRepetidoERecusado() {
        val agendada = visita(a, a101, sindicoA)
        val pedido = """{"visitaId":$agendada}"""
        assertEquals(409, status("POST", rota(a, idA), porteiroA, pedido))
        assertTrue(publicados.isEmpty())
        liberar(a, agendada, porteiroA)
        assertEquals(201, status("POST", rota(a, idA), porteiroA, pedido))
        assertEquals(409, status("POST", rota(a, idA), porteiroA, pedido))
        assertEquals(1, publicados.size)
    }

    @Test
    fun porteiroAbreEOPedidoFicaAuditado() {
        val visitaA = visita(a, a101, sindicoA)
        liberar(a, visitaA, porteiroA)
        val resposta = chamar("POST", rota(a, idA), porteiroA, """{"visitaId":$visitaA,"condominioId":${b.id}}""")
        assertEquals(201, resposta.status, resposta.corpo)
        assertEquals(listOf("esp-cmd-a"), publicados)
        val corpo = resposta.json
        assertEquals("ENVIADO", corpo["status"].asText())
        assertEquals(a.id, corpo["condominioId"].asLong())
        assertEquals(visitaA, corpo["visitaId"].asLong())
        assertEquals("Pessoa porteiro-cmd-a", corpo["solicitadoPor"].asText())
        assertFalse(corpo["confirmacaoFisica"].asBoolean(), "o firmware não confirma a abertura")
        assertFalse(corpo["simulado"].asBoolean())
        assertFalse(corpo["enviadoEm"].isNull)

        val id = corpo["id"].asLong()
        val gravado = comandos.findById(id).orElseThrow()
        val vinculoDoPorteiro = vinculos.findById(gravado.solicitadoPor.id!!).orElseThrow()
        assertEquals(porteiroA.id, vinculoDoPorteiro.usuario.id)
        assertEquals(id, ler("/api/condominios/${a.id}/comandos/$id", sindicoA)["id"].asLong())
        assertTrue(id in ids(rota(a, idA), porteiroA))
        assertEquals(404, status("GET", "/api/condominios/${b.id}/comandos/$id", porteiroB))
        assertEquals(403, status("GET", "/api/condominios/${a.id}/comandos/$id", porteiroB))
        assertEquals(403, status("GET", "/api/condominios/${a.id}/comandos/$id", moradorA))
        assertEquals(404, status("GET", rota(b, idA), porteiroB))
    }

    @Test
    fun quemNaoEPorteiroDoCondominioNaoComanda() {
        val antes = comandos.count()
        for (quem in listOf(sindicoA, moradorA, antigoAdmin, porteiroB)) {
            assertEquals(403, status("POST", rota(a, idA), quem), quem.email)
        }
        assertEquals(401, chamar("POST", rota(a, idA)).status)
        assertEquals(404, status("POST", rota(b, idA), porteiroB))
        assertEquals(404, status("POST", rota(a, idB), porteiroA))
        assertEquals(404, status("POST", rota(a, idA), porteiroA, """{"visitaId":${visita(b, b101, sindicoB)}}"""))
        for (quem in listOf(porteiroA, antigoAdmin)) assertEquals(403, status("POST", "/api/dispositivos/esp-cmd-a/abrir", quem))
        assertTrue(publicados.isEmpty())
        assertEquals(antes, comandos.count())
    }

    @Test
    fun visitaRecusadaOuCanceladaNaoAcionaOEquipamento() {
        val recusada = visita(a, a101, sindicoA)
        assertEquals(200, status("POST", "/api/condominios/${a.id}/visitas/$recusada/recusar", porteiroA,
            """{"motivo":"Foto não confere"}"""))
        val cancelada = visita(a, a101, sindicoA)
        assertEquals(200, status("POST", "/api/condominios/${a.id}/visitas/$cancelada/cancelar", sindicoA))
        val antes = comandos.count()
        for (visita in listOf(recusada, cancelada)) {
            assertEquals(409, status("POST", rota(a, idA), porteiroA, """{"visitaId":$visita}"""))
        }
        assertTrue(publicados.isEmpty())
        assertEquals(antes, comandos.count())
    }

    @Test
    fun vinculoSuspensoPerdeOComando() {
        val temporario = membro("porteiro-cmd-temp", a, PORTARIA)
        val vinculo = vinculos.findAll().single { it.usuario.id == temporario.id }
        vinculos.save(vinculo.copy(status = StatusVinculo.SUSPENSO))
        assertEquals(403, status("POST", rota(a, idA), temporario))
        assertTrue(publicados.isEmpty())
    }

    @Test
    fun equipamentoNaoAtivadoNaoRecebeComando() {
        val id = ativar(a, sindicoA, "esp-cmd-desligado")
        assertEquals(200, status("POST", "/api/condominios/${a.id}/dispositivos/$id/desativar", sindicoA))
        assertEquals(409, status("POST", rota(a, id), porteiroA))
        assertTrue(publicados.isEmpty())
    }

    @Test
    fun falhaEBloqueioSaoRegistradosESinalizados() {
        falha = "Não foi possível conectar ao broker MQTT"
        val recusado = chamar("POST", rota(a, idA), porteiroA)
        assertEquals(502, recusado.status, recusado.corpo)
        assertEquals("FALHOU", recusado.json["status"].asText())
        assertEquals(falha, recusado.json["motivoFalha"].asText())
        assertTrue(recusado.json["enviadoEm"].isNull)
        assertEquals(StatusComando.FALHOU, comandos.findById(recusado.json["id"].asLong()).orElseThrow().status)

        falha = null
        bloqueio = "O MQTT está desligado neste servidor"
        val bloqueado = chamar("POST", rota(a, idA), porteiroA)
        assertEquals(503, bloqueado.status, bloqueado.corpo)
        assertEquals("FALHOU", bloqueado.json["status"].asText())
        assertEquals(bloqueio, bloqueado.json["mensagem"].asText())
        assertTrue(publicados.isEmpty())
    }

    @Test
    fun pedidoInterrompidoExpiraNaLeitura() {
        val dispositivo = dispositivos.findById(idA).orElseThrow()
        val vinculo = vinculos.findAll().first { it.usuario.id == porteiroA.id }
        val antigo = comandos.save(ComandoDispositivo(
            dispositivo = dispositivo, condominio = a, solicitadoPor = vinculo, transporte = ModoTransporte.MQTT,
            solicitadoEm = Instant.now().minusSeconds(120)
        ))
        assertEquals("EXPIRADO", ler("/api/condominios/${a.id}/comandos/${antigo.id}", porteiroA)["status"].asText())
        assertEquals(StatusComando.EXPIRADO, comandos.findById(antigo.id!!).orElseThrow().status)
    }
}
