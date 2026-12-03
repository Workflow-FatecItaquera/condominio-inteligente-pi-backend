package com.example.condominio

import com.example.condominio.model.*
import com.example.condominio.repository.*
import com.example.condominio.service.UsuarioService
import com.example.condominio.service.VinculoService
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.context.SpringBootTest
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.util.UUID

/** Ocorrências: autoria, papéis locais, visibilidade e isolamento entre dois condomínios. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:ocorrencias;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "app.mqtt.enabled=false"
])
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class OcorrenciasAutorizacaoTests {

    @Value("\${local.server.port}") private var porta: Int = 0
    @Autowired private lateinit var usuarioService: UsuarioService
    @Autowired private lateinit var vinculoService: VinculoService
    @Autowired private lateinit var usuarios: UsuarioRepository
    @Autowired private lateinit var condominios: CondominioRepository
    @Autowired private lateinit var ocorrencias: OcorrenciaRepository
    @Autowired private lateinit var vinculos: VinculoCondominioRepository

    private val http = HttpClient.newHttpClient()
    private val conversor = ObjectMapper()
    private val senha = UUID.randomUUID().toString()
    private var sequencia = 10

    private class Pessoa(val id: Long, val token: String)

    private lateinit var norte: Condominio
    private lateinit var sul: Condominio
    private lateinit var sindicoNorte: Pessoa
    private lateinit var sindicoSul: Pessoa
    private lateinit var porteiroNorte: Pessoa
    private lateinit var moradorA: Pessoa
    private lateinit var moradorB: Pessoa
    private lateinit var moradorSul: Pessoa
    private lateinit var admin: Pessoa
    private lateinit var vinculoA: VinculoCondominio
    private lateinit var vinculoB: VinculoCondominio

    private lateinit var restritaA: Ocorrencia
    private lateinit var restritaB: Ocorrencia
    private lateinit var portariaB: Ocorrencia
    private lateinit var condominioB: Ocorrencia
    private lateinit var legada: Ocorrencia
    private lateinit var restritaSul: Ocorrencia

    private fun chamar(metodo: String, caminho: String, quem: Pessoa, corpo: String? = null): HttpResponse<String> {
        val pedido = HttpRequest.newBuilder(URI.create("http://localhost:$porta$caminho"))
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer ${quem.token}")
            .method(metodo, corpo?.let { HttpRequest.BodyPublishers.ofString(it) } ?: HttpRequest.BodyPublishers.noBody())
        return http.send(pedido.build(), HttpResponse.BodyHandlers.ofString())
    }

    private fun status(metodo: String, caminho: String, quem: Pessoa, corpo: String? = null) =
        chamar(metodo, caminho, quem, corpo).statusCode()

    private fun fixtures() = setOf(restritaA, restritaB, portariaB, condominioB, legada, restritaSul).map { it.id!! }.toSet()

    /** Só as ocorrências preparadas em [preparar]: os demais testes criam registros novos. */
    private fun idsFixos(quem: Pessoa) = ids(quem).intersect(fixtures())

    private fun ids(quem: Pessoa): Set<Long> {
        val resposta = chamar("GET", "/api/ocorrencias", quem)
        assertEquals(200, resposta.statusCode(), resposta.body())
        return Regex("\\{\"id\":(\\d+)").findAll(resposta.body()).map { it.groupValues[1].toLong() }.toSet()
    }

    private fun pessoa(nome: String): Pessoa {
        val numero = sequencia++
        val email = "$nome$numero@example.test"
        assertTrue(usuarioService.cadastrar(Usuario(nome = nome, cpf = "800000000$numero", email = email, senha = senha)))
        val login = chamar("POST", "/auth/login", Pessoa(0, ""), """{"email":"$email","senha":"$senha"}""")
        assertEquals(200, login.statusCode())
        return Pessoa(usuarios.findByEmail(email)!!.id!!, login.body())
    }

    private fun condominio(nome: String, cnpj: String) = condominios.save(
        Condominio(nome = nome, rua = "Rua", numero = 1, bairro = "Centro", cidade = "SP", cnpj = cnpj,
            statusVerificacao = StatusVerificacao.VERIFICADO)
    )

    private fun membro(nome: String, onde: Condominio, papel: PapelCondominio): Pair<Pessoa, VinculoCondominio> {
        val pessoa = pessoa(nome)
        return pessoa to vinculoService.vincular(pessoa.id, onde.id!!, setOf(papel))
    }

    private fun ocorrencia(
        onde: Condominio, autor: VinculoCondominio?, visibilidade: VisibilidadeOcorrencia,
        descricao: String, status: String = "Aberta"
    ) = ocorrencias.save(
        Ocorrencia(condominio = onde, descricao = descricao, categoria = "Barulho", status = status,
            autor = autor, visibilidade = visibilidade)
    )

    private fun json(onde: Condominio, descricao: String, status: String = "Aberta", extra: String = "") =
        """{"condominioId":${onde.id},"descricao":"$descricao","categoria":"Barulho","status":"$status"$extra}"""

    @BeforeAll
    fun preparar() {
        norte = condominio("Ocorrencias Norte", "44000000000101")
        sul = condominio("Ocorrencias Sul", "44000000000102")
        sindicoNorte = membro("sindiconorte", norte, PapelCondominio.SINDICO).first
        sindicoSul = membro("sindicosul", sul, PapelCondominio.SINDICO).first
        porteiroNorte = membro("porteironorte", norte, PapelCondominio.PORTARIA).first
        membro("moradora", norte, PapelCondominio.MORADOR).let { moradorA = it.first; vinculoA = it.second }
        membro("moradorb", norte, PapelCondominio.MORADOR).let { moradorB = it.first; vinculoB = it.second }
        val (ms, vinculoSul) = membro("moradorsul", sul, PapelCondominio.MORADOR)
        moradorSul = ms
        val administrador = pessoa("administrador")
        usuarios.save(usuarios.findById(administrador.id).get().copy(papelGlobal = PapelGlobal.ADMIN))
        admin = administrador

        restritaA = ocorrencia(norte, vinculoA, VisibilidadeOcorrencia.RESTRITA, "Restrita da moradora A")
        restritaB = ocorrencia(norte, vinculoB, VisibilidadeOcorrencia.RESTRITA, "Restrita do morador B")
        portariaB = ocorrencia(norte, vinculoB, VisibilidadeOcorrencia.PORTARIA, "Liberada para a portaria")
        condominioB = ocorrencia(norte, vinculoB, VisibilidadeOcorrencia.CONDOMINIO, "Liberada para o condomínio")
        legada = ocorrencia(norte, null, VisibilidadeOcorrencia.RESTRITA, "Registro anterior sem autor")
        restritaSul = ocorrencia(sul, vinculoSul, VisibilidadeOcorrencia.RESTRITA, "Restrita do condomínio sul")
    }

    @Test
    fun listagemRespeitaAutoriaPapelEVisibilidade() {
        assertEquals(setOf(restritaA.id!!, condominioB.id!!), idsFixos(moradorA))
        assertEquals(setOf(restritaB.id!!, portariaB.id!!, condominioB.id!!), idsFixos(moradorB))
        assertEquals(setOf(portariaB.id!!, condominioB.id!!), idsFixos(porteiroNorte))
        assertEquals(
            setOf(restritaA.id!!, restritaB.id!!, portariaB.id!!, condominioB.id!!, legada.id!!), idsFixos(sindicoNorte)
        )
        assertEquals(setOf(restritaSul.id!!), idsFixos(sindicoSul))
        assertEquals(setOf(restritaSul.id!!), idsFixos(moradorSul))
    }

    @Test
    fun consultaPorIdEscondeOQueNaoPodeVer() {
        assertEquals(200, status("GET", "/api/ocorrencias/${restritaA.id}", moradorA))
        assertEquals(404, status("GET", "/api/ocorrencias/${restritaB.id}", moradorA))
        assertEquals(404, status("GET", "/api/ocorrencias/${restritaB.id}", porteiroNorte))
        assertEquals(200, status("GET", "/api/ocorrencias/${portariaB.id}", porteiroNorte))
        assertEquals(404, status("GET", "/api/ocorrencias/${portariaB.id}", moradorA))
        assertEquals(200, status("GET", "/api/ocorrencias/${legada.id}", sindicoNorte))
        assertEquals(404, status("GET", "/api/ocorrencias/${legada.id}", moradorA))
        // Outro condomínio: 404, mesmo para o síndico de lá.
        assertEquals(404, status("GET", "/api/ocorrencias/${restritaA.id}", sindicoSul))
        assertEquals(404, status("GET", "/api/ocorrencias/${restritaSul.id}", sindicoNorte))
        assertEquals(404, status("GET", "/api/ocorrencias/${condominioB.id}", moradorSul))
    }

    @Test
    fun administradorGlobalNaoOperaOcorrencias() {
        assertEquals(emptySet<Long>(), ids(admin))
        assertEquals(404, status("GET", "/api/ocorrencias/${condominioB.id}", admin))
        assertEquals(403, status("POST", "/api/ocorrencias", admin, json(norte, "Tentativa do administrador")))
        assertEquals(404, status("GET", "/api/ocorrencias/busca/Barulho", admin))
    }

    @Test
    fun autoriaEStatusInicialVemDaSessao() {
        val extra = ",\"autorId\":${vinculoB.id},\"visibilidade\":\"CONDOMINIO\""
        val corpo = json(norte, "Criada pela moradora A", "Resolvida", extra)
        assertEquals(201, status("POST", "/api/ocorrencias", moradorA, corpo))
        val criada = ocorrencias.findAll().first { it.descricao == "Criada pela moradora A" }
        assertEquals(vinculoA.id, criada.autor?.id)
        assertEquals("Aberta", criada.status)
        assertNull(criada.resposta)
        assertEquals(VisibilidadeOcorrencia.CONDOMINIO, criada.visibilidade)
        // Condomínio alheio e sem vínculo continuam barrados.
        assertEquals(403, status("POST", "/api/ocorrencias", moradorSul, json(norte, "Condomínio que não é dele")))
        // O síndico escolhe o status; o autor continua sendo ele.
        assertEquals(201, status("POST", "/api/ocorrencias", sindicoNorte, json(norte, "Criada pelo síndico", "Em andamento")))
        val doSindico = ocorrencias.findAll().first { it.descricao == "Criada pelo síndico" }
        assertEquals("Em andamento", doSindico.status)
        assertNotEquals(vinculoA.id, doSindico.autor?.id)
    }

    @Test
    fun autorEditaEApagaApenasEnquantoAberta() {
        val propria = ocorrencia(norte, vinculoA, VisibilidadeOcorrencia.RESTRITA, "Ocorrência editável da A")
        val corpo = """{"condominioId":"${norte.id}","categoria":"Limpeza","descricao":"Descrição ajustada pela autora"}"""
        assertEquals(204, status("PUT", "/api/portal/ocorrencias/${propria.id}", moradorA, corpo))
        val editada = ocorrencias.findById(propria.id!!).get()
        assertEquals("Descrição ajustada pela autora", editada.descricao)
        assertEquals(vinculoA.id, editada.autor?.id)
        assertEquals("Aberta", editada.status)

        // Quem enxerga mas não é o autor não altera nem apaga; quem não enxerga recebe 404.
        assertEquals(403, status("PUT", "/api/portal/ocorrencias/${condominioB.id}", moradorA, corpo))
        assertEquals(403, status("DELETE", "/api/portal/ocorrencias/${condominioB.id}", moradorA))
        assertEquals(403, status("DELETE", "/api/portal/ocorrencias/${portariaB.id}", porteiroNorte))
        assertEquals(404, status("PUT", "/api/portal/ocorrencias/${restritaB.id}", moradorA, corpo))
        assertEquals(404, status("DELETE", "/api/portal/ocorrencias/${propria.id}", sindicoSul))

        // Depois que a administração atende, o autor não apaga mais.
        val atendida = ocorrencia(norte, vinculoA, VisibilidadeOcorrencia.RESTRITA, "Ocorrência já atendida", "Em andamento")
        assertEquals(403, status("DELETE", "/api/portal/ocorrencias/${atendida.id}", moradorA))
        assertEquals(403, status("PUT", "/api/portal/ocorrencias/${atendida.id}", moradorA, corpo))

        assertEquals(204, status("DELETE", "/api/portal/ocorrencias/${propria.id}", moradorA))
        assertEquals(404, status("GET", "/api/ocorrencias/${propria.id}", moradorA))
    }

    @Test
    fun sindicoGerenciaSoOProprioCondominio() {
        val alvo = ocorrencia(norte, vinculoB, VisibilidadeOcorrencia.RESTRITA, "Ocorrência para o síndico gerir")
        assertEquals(404, status("PUT", "/api/ocorrencias/${alvo.id}", sindicoSul, json(norte, "Síndico de outro condomínio")))
        assertEquals(404, status("DELETE", "/api/ocorrencias/${alvo.id}", sindicoSul))
        assertEquals(200, status("PUT", "/api/ocorrencias/${alvo.id}", sindicoNorte, json(norte, "Síndico atualizando a ocorrência", "Em andamento")))
        val atualizada = ocorrencias.findById(alvo.id!!).get()
        assertEquals("Em andamento", atualizada.status)
        assertEquals(vinculoB.id, atualizada.autor?.id)
        assertEquals(400, status("PUT", "/api/ocorrencias/${alvo.id}", sindicoNorte, json(sul, "Mudando de condomínio")))
        assertEquals(200, status("DELETE", "/api/ocorrencias/${alvo.id}", sindicoNorte))
        assertEquals(404, status("GET", "/api/ocorrencias/${alvo.id}", sindicoNorte))
    }

    private fun lido(caminho: String, quem: Pessoa): JsonNode {
        val resposta = chamar("GET", caminho, quem)
        assertEquals(200, resposta.statusCode(), resposta.body())
        return conversor.readTree(resposta.body())
    }

    private fun gravada(o: Ocorrencia) = ocorrencias.findById(o.id!!).get()

    private fun portalJson(onde: Condominio, descricao: String, extra: String = "") =
        """{"condominioId":"${onde.id}","categoria":"Barulho","descricao":"$descricao"$extra}"""

    @Test
    fun edicaoSemVisibilidadeMantemAAnteriorNasDuasApis() {
        val alvo = ocorrencia(norte, vinculoA, VisibilidadeOcorrencia.CONDOMINIO, "Visibilidade que precisa ficar")
        for (extra in listOf("", ",\"visibilidade\":null")) {
            assertEquals(200, status("PUT", "/api/ocorrencias/${alvo.id}", moradorA, json(norte, "Editada pela API", extra = extra)))
            assertEquals(VisibilidadeOcorrencia.CONDOMINIO, gravada(alvo).visibilidade)
        }
        for (extra in listOf("", ",\"visibilidade\":\"\"")) {
            assertEquals(204, status("PUT", "/api/portal/ocorrencias/${alvo.id}", sindicoNorte, portalJson(norte, "Editada pelo portal", extra)))
            assertEquals(VisibilidadeOcorrencia.CONDOMINIO, gravada(alvo).visibilidade)
        }
        // O atendimento pela administração também não mexe em quem enxerga.
        assertEquals(204, status("POST", "/api/portal/ocorrencias/${alvo.id}/acoes/atender", sindicoNorte, """{"resposta":""}"""))
        assertEquals(VisibilidadeOcorrencia.CONDOMINIO, gravada(alvo).visibilidade)
    }

    @Test
    fun somenteAutorEAdministracaoMudamAVisibilidade() {
        val alvo = ocorrencia(norte, vinculoB, VisibilidadeOcorrencia.CONDOMINIO, "Todos enxergam esta")
        val restringir = json(norte, "Tentando restringir", extra = ",\"visibilidade\":\"RESTRITA\"")
        for (quem in listOf(moradorA, porteiroNorte))
            assertEquals(403, status("PUT", "/api/ocorrencias/${alvo.id}", quem, restringir))
        assertEquals(403, status("PUT", "/api/portal/ocorrencias/${alvo.id}", porteiroNorte,
            portalJson(norte, "Tentando restringir", ",\"visibilidade\":\"RESTRITA\"")))
        assertEquals(404, status("PUT", "/api/ocorrencias/${alvo.id}", sindicoSul, restringir))
        assertEquals(VisibilidadeOcorrencia.CONDOMINIO, gravada(alvo).visibilidade)

        assertEquals(200, status("PUT", "/api/ocorrencias/${alvo.id}", moradorB,
            json(norte, "O autor restringe", extra = ",\"visibilidade\":\"PORTARIA\"")))
        assertEquals(VisibilidadeOcorrencia.PORTARIA, gravada(alvo).visibilidade)
        assertEquals(404, status("GET", "/api/ocorrencias/${alvo.id}", moradorA))
        assertEquals(204, status("PUT", "/api/portal/ocorrencias/${alvo.id}", sindicoNorte,
            portalJson(norte, "A administração restringe", ",\"visibilidade\":\"RESTRITA\"")))
        assertEquals(404, status("GET", "/api/ocorrencias/${alvo.id}", porteiroNorte))

        // Valor desconhecido é recusado sem alterar o registro.
        val invalido = ",\"visibilidade\":\"PUBLICA\""
        assertEquals(400, status("PUT", "/api/ocorrencias/${alvo.id}", moradorB, json(norte, "Valor desconhecido", extra = invalido)))
        assertEquals(400, status("PUT", "/api/portal/ocorrencias/${alvo.id}", moradorB, portalJson(norte, "Valor desconhecido", invalido)))
        assertEquals(VisibilidadeOcorrencia.RESTRITA, gravada(alvo).visibilidade)
    }

    @Test
    fun apiLegadaSegueAsMesmasRegrasDoPortalEOAutorNaoETrocado() {
        val propria = ocorrencia(norte, vinculoA, VisibilidadeOcorrencia.RESTRITA, "Própria pela API legada")
        val falsificada = json(norte, "Ajustada pela autora", extra = ",\"autorId\":${vinculoB.id},\"autor\":{\"id\":${vinculoB.id}}")
        assertEquals(200, status("PUT", "/api/ocorrencias/${propria.id}", moradorA, falsificada))
        assertEquals(vinculoA.id, gravada(propria).autor?.id)
        assertEquals(403, status("PUT", "/api/ocorrencias/${propria.id}", moradorA, json(norte, "Mudando o status", "Resolvida")))
        assertEquals("Aberta", gravada(propria).status)
        assertEquals(403, status("DELETE", "/api/ocorrencias/${condominioB.id}", moradorA))
        assertEquals(404, status("DELETE", "/api/ocorrencias/${propria.id}", moradorSul))
        assertEquals(200, status("DELETE", "/api/ocorrencias/${propria.id}", moradorA))
        assertFalse(gravada(propria).active)
    }

    @Test
    fun cadaRegistroInformaOQueASessaoPodeFazer() {
        fun marcas(n: JsonNode) = listOf("podeEditar", "podeExcluir").map { n.get(it).asBoolean() }
        val sim = listOf(true, true)
        val nao = listOf(false, false)
        for ((quem, esperado) in listOf(moradorB to sim, moradorA to nao, porteiroNorte to nao, sindicoNorte to sim)) {
            assertEquals(esperado, marcas(lido("/api/ocorrencias/${condominioB.id}", quem)))
            assertEquals(esperado, marcas(lido("/api/portal/ocorrencias/${condominioB.id}", quem)))
        }
        val acoes = lido("/api/portal/ocorrencias/${condominioB.id}", moradorB).get("acoes")
        assertEquals(0, acoes.size())
        assertTrue(lido("/api/ocorrencias/${condominioB.id}", sindicoNorte).get("podeGerenciar").asBoolean())
        assertFalse(lido("/api/ocorrencias/${condominioB.id}", moradorB).get("podeGerenciar").asBoolean())
        // Depois do atendimento o autor perde os botões.
        val atendida = ocorrencia(norte, vinculoA, VisibilidadeOcorrencia.RESTRITA, "Atendida, sem botões", "Em andamento")
        assertEquals(nao, marcas(lido("/api/ocorrencias/${atendida.id}", moradorA)))
    }

    @Test
    fun registroSemAutoriaFicaSoComAAdministracao() {
        val antigo = ocorrencia(norte, null, VisibilidadeOcorrencia.RESTRITA, "Registro antigo para a gestão")
        for (quem in listOf(moradorA, moradorB, porteiroNorte)) {
            assertEquals(404, status("GET", "/api/ocorrencias/${antigo.id}", quem))
            assertEquals(404, status("DELETE", "/api/ocorrencias/${antigo.id}", quem))
        }
        assertEquals(200, status("PUT", "/api/ocorrencias/${antigo.id}", sindicoNorte, json(norte, "Registro antigo atualizado")))
        assertNull(gravada(antigo).autor)
        assertEquals(VisibilidadeOcorrencia.RESTRITA, gravada(antigo).visibilidade)
        assertTrue(gravada(antigo).active)
    }

    @Test
    fun administradorGlobalSoAgePeloPapelLocalQueTiver() {
        fun noMenu(quem: Pessoa, parametros: String) =
            lido("/api/menu$parametros", quem).any { it.get("id").asText() == "ocorrencias" }
        assertFalse(noMenu(admin, ""))
        assertFalse(noMenu(admin, "?condominioId=${norte.id}"))
        assertTrue(noMenu(moradorA, "?condominioId=${norte.id}"))
        assertEquals(0, lido("/api/portal/ocorrencias", admin).get("total").asInt())
        assertFalse(lido("/api/indicadores", admin).has("Ocorrências abertas"))
        assertEquals(403, status("POST", "/api/portal/ocorrencias", admin, portalJson(norte, "Tentativa pelo portal")))
        assertEquals(404, status("DELETE", "/api/ocorrencias/${condominioB.id}", admin))
        assertEquals(404, status("POST", "/api/portal/ocorrencias/${condominioB.id}/acoes/atender", admin, """{"resposta":""}"""))

        // Administrador que também mora no condomínio: vale o que vale para um morador.
        val morador = pessoa("administradormorador")
        usuarios.save(usuarios.findById(morador.id).get().copy(papelGlobal = PapelGlobal.ADMIN))
        vinculoService.vincular(morador.id, norte.id!!, setOf(PapelCondominio.MORADOR))
        assertEquals(setOf(condominioB.id!!), idsFixos(morador))
        assertTrue(noMenu(morador, "?condominioId=${norte.id}"))
        assertEquals(403, status("DELETE", "/api/ocorrencias/${condominioB.id}", morador))
        assertEquals(201, status("POST", "/api/ocorrencias", morador, json(norte, "Relato do administrador morador", "Resolvida")))
        assertEquals("Aberta", ocorrencias.findAll().first { it.descricao == "Relato do administrador morador" }.status)
    }

    @Test
    fun metricasContamSoOQueCadaUmEnxerga() {
        fun abertas(quem: Pessoa) = lido("/api/indicadores?condominioId=${sul.id}", quem).get("Ocorrências abertas").asInt()
        val antes = abertas(sindicoSul)
        assertEquals(antes, abertas(moradorSul))
        // Quem não tem acesso às ocorrências do condomínio não recebe o contador.
        listOf(moradorA, admin).forEach {
            assertFalse(lido("/api/indicadores?condominioId=${sul.id}", it).has("Ocorrências abertas"))
        }
    }

    @Test
    fun vinculoSuspensoPerdeOAcessoAteAsProprias() {
        val (pessoa, vinculo) = membro("suspenso", norte, PapelCondominio.MORADOR)
        val propria = ocorrencia(norte, vinculo, VisibilidadeOcorrencia.RESTRITA, "Própria de quem foi suspenso")
        assertEquals(200, status("GET", "/api/ocorrencias/${propria.id}", pessoa))
        vinculos.save(vinculos.findById(vinculo.id!!).get().copy(status = StatusVinculo.SUSPENSO))
        assertEquals(404, status("GET", "/api/ocorrencias/${propria.id}", pessoa))
        assertEquals(emptySet<Long>(), ids(pessoa))
        assertEquals(403, status("POST", "/api/ocorrencias", pessoa, json(norte, "Depois de suspenso")))
    }

    @Test
    fun buscaPorCategoriaNaoVazaOcorrenciaAlheia() {
        val resposta = chamar("GET", "/api/ocorrencias/busca/Barulho", moradorA)
        assertEquals(200, resposta.statusCode())
        assertFalse(resposta.body().contains("Restrita do morador B"))
        assertTrue(resposta.body().contains("Restrita da moradora A"))
    }
}
