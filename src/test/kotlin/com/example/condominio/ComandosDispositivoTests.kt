package com.example.condominio

import com.example.condominio.model.*
import com.example.condominio.model.PapelCondominio.MORADOR
import com.example.condominio.model.PapelCondominio.PORTARIA
import com.example.condominio.model.PapelCondominio.SINDICO
import com.example.condominio.mqtt.FalhaNoTransporte
import com.example.condominio.mqtt.TransporteDeComandos
import com.example.condominio.repository.ComandoDispositivoRepository
import com.example.condominio.repository.DispositivoRepository
import com.example.condominio.repository.VinculoCondominioRepository
import com.example.condominio.service.LogMovimentoService
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import java.time.Instant
import java.util.UUID

/** Transporte falso: registra o que sairia e permite provocar bloqueio e falha. Nada vai à rede. */
class TransporteFalso : TransporteDeComandos {
    override val modo = ModoTransporte.MQTT
    val publicados = mutableListOf<Pair<String, String>>()
    @Volatile var bloqueio: String? = null
    @Volatile var falha: String? = null

    override fun indisponibilidade() = bloqueio

    override fun publicar(topico: String, corpo: String) {
        falha?.let { throw FalhaNoTransporte(it) }
        publicados.add(topico to corpo)
    }
}

/** Autorização, auditoria e resultado dos pedidos de abertura entre dois condomínios. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:comandos-dispositivos;MODE=MySQL;DB_CLOSE_DELAY=-1"
])
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Import(ComandosDispositivoTests.Configuracao::class)
class ComandosDispositivoTests : ApoioDeTeste() {

    @TestConfiguration(proxyBeanMethods = false)
    class Configuracao {
        @Bean @Primary fun transporteFalso() = TransporteFalso()
    }

    @Autowired private lateinit var transporte: TransporteFalso
    @Autowired private lateinit var eventos: LogMovimentoService
    @Autowired private lateinit var comandos: ComandoDispositivoRepository
    @Autowired private lateinit var dispositivos: DispositivoRepository
    @Autowired private lateinit var vinculos: VinculoCondominioRepository

    private lateinit var a: Condominio
    private lateinit var b: Condominio
    private lateinit var a101: Apartamento
    private lateinit var b101: Apartamento
    private lateinit var admin: Pessoa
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
        admin = administrador()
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
        transporte.publicados.clear()
        transporte.bloqueio = null
        transporte.falha = null
    }

    private fun ativar(onde: Condominio, sindico: Pessoa, deviceId: String): Long {
        val codigo = UUID.randomUUID().toString()
        criado("/admin/dispositivos", admin,
            """{"identificadorExterno":"$deviceId","numeroSerie":"SN-$deviceId","codigoAtivacao":"$codigo"}""")
        val resposta = chamar("POST", "/api/condominios/${onde.id}/dispositivos/ativar", sindico,
            """{"identificadorExterno":"$deviceId","codigoAtivacao":"$codigo"}""")
        assertEquals(200, resposta.status, resposta.corpo)
        return resposta.json["id"].asLong()
    }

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
        transporte.bloqueio = "O MQTT está desligado neste servidor"
        assertEquals(transporte.bloqueio, ler(status, porteiroA)["motivoIndisponibilidade"].asText())
        assertEquals(403, status("GET", status, porteiroB))
        assertEquals(403, status("GET", status, moradorA))
        assertEquals(404, status("GET", "/api/condominios/${b.id}/dispositivos/$idA/status", porteiroB))
        assertTrue(ler("/api/condominios/${b.id}/dispositivos", porteiroB).single()["ultimoMovimento"].isNull)
    }

    @Test
    fun porteiroAbreEOPedidoFicaAuditado() {
        val visitaA = visita(a, a101, sindicoA)
        val resposta = chamar("POST", rota(a, idA), porteiroA, """{"visitaId":$visitaA,"condominioId":${b.id}}""")
        assertEquals(201, resposta.status, resposta.corpo)
        assertEquals(listOf("condominio/esp-cmd-a/comandos" to """{"command":"OPEN"}"""), transporte.publicados)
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
        for (quem in listOf(sindicoA, moradorA, admin, porteiroB)) {
            assertEquals(403, status("POST", rota(a, idA), quem), quem.email)
        }
        assertEquals(401, chamar("POST", rota(a, idA)).status)
        // Equipamento e visita de outro condomínio não são alcançados nem pelo próprio porteiro.
        assertEquals(404, status("POST", rota(b, idA), porteiroB))
        assertEquals(404, status("POST", rota(a, idB), porteiroA))
        assertEquals(404, status("POST", rota(a, idA), porteiroA, """{"visitaId":${visita(b, b101, sindicoB)}}"""))
        // As rotas antigas continuam fechadas para todos.
        for (quem in listOf(porteiroA, admin)) assertEquals(403, status("POST", "/api/dispositivos/esp-cmd-a/abrir", quem))
        assertTrue(transporte.publicados.isEmpty())
        assertEquals(antes, comandos.count())
    }

    @Test
    fun vinculoSuspensoPerdeOComando() {
        val temporario = membro("porteiro-cmd-temp", a, PORTARIA)
        val vinculo = vinculos.findAll().single { it.usuario.id == temporario.id }
        vinculos.save(vinculo.copy(status = StatusVinculo.SUSPENSO))
        assertEquals(403, status("POST", rota(a, idA), temporario))
        assertTrue(transporte.publicados.isEmpty())
    }

    @Test
    fun equipamentoNaoAtivadoNaoRecebeComando() {
        val id = ativar(a, sindicoA, "esp-cmd-desligado")
        assertEquals(200, status("POST", "/api/condominios/${a.id}/dispositivos/$id/desativar", sindicoA))
        assertEquals(409, status("POST", rota(a, id), porteiroA))
        assertTrue(transporte.publicados.isEmpty())
    }

    @Test
    fun falhaEBloqueioSaoRegistradosESinalizados() {
        transporte.falha = "Não foi possível conectar ao broker MQTT"
        val falha = chamar("POST", rota(a, idA), porteiroA)
        assertEquals(502, falha.status, falha.corpo)
        assertEquals("FALHOU", falha.json["status"].asText())
        assertEquals(transporte.falha, falha.json["motivoFalha"].asText())
        assertTrue(falha.json["enviadoEm"].isNull)
        assertEquals(StatusComando.FALHOU, comandos.findById(falha.json["id"].asLong()).orElseThrow().status)

        transporte.falha = null
        transporte.bloqueio = "O MQTT está desligado neste servidor"
        val bloqueado = chamar("POST", rota(a, idA), porteiroA)
        assertEquals(503, bloqueado.status, bloqueado.corpo)
        assertEquals("FALHOU", bloqueado.json["status"].asText())
        assertEquals(transporte.bloqueio, bloqueado.json["mensagem"].asText())
        assertTrue(transporte.publicados.isEmpty())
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
