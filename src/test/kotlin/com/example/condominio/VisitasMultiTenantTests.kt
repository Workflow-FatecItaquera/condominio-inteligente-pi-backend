package com.example.condominio

import com.example.condominio.model.*
import com.example.condominio.repository.*
import com.example.condominio.service.UsuarioService
import com.example.condominio.service.VinculoService
import jakarta.servlet.Filter
import org.junit.jupiter.api.*
import org.junit.jupiter.api.Assertions.*
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.HttpMethod
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.time.*
import java.util.UUID
import java.util.concurrent.*

@SpringBootTest(properties = [
    "spring.datasource.url=jdbc:h2:mem:visitas;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "app.mqtt.enabled=false"
])
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class VisitasMultiTenantTests {
    @Autowired private lateinit var web: WebApplicationContext
    @Autowired @Qualifier("springSecurityFilterChain") private lateinit var seguranca: Filter
    @Autowired private lateinit var json: ObjectMapper
    @Autowired private lateinit var condominios: CondominioRepository
    @Autowired private lateinit var apartamentos: ApartamentoRepository
    @Autowired private lateinit var contas: UsuarioService
    @Autowired private lateinit var usuarios: UsuarioRepository
    @Autowired private lateinit var vinculos: VinculoService
    @Autowired private lateinit var visitas: VisitaRepository
    @Autowired private lateinit var visitantes: VisitanteRepository
    @Autowired private lateinit var jdbc: JdbcTemplate
    private lateinit var mvc: MockMvc
    private lateinit var a: Condominio
    private lateinit var b: Condominio
    private lateinit var ap: Apartamento
    private lateinit var vizinho: Apartamento
    private lateinit var apB: Apartamento
    private lateinit var morador: String
    private lateinit var outro: String
    private lateinit var portaria: String
    private lateinit var sindico: String
    private lateinit var admin: String
    private lateinit var semVinculo: String
    private lateinit var moradorB: String
    private var sequencia = 10
    private val base get() = "/api/condominios/${a.id}"
    private val baseB get() = "/api/condominios/${b.id}"

    private fun conta(papel: PapelCondominio? = null, cond: Condominio? = null, unidade: Apartamento? = null,
                      global: Boolean = false): Pair<String, Long?> {
        val n = sequencia++
        val email = "p$n@visitas.test"
        val senha = UUID.randomUUID().toString()
        assertTrue(contas.cadastrar(Usuario(nome = "Pessoa $n", cpf = "812340000$n", email = email, senha = senha)))
        val u = usuarios.findByEmail(email)!!
        if (global) usuarios.save(u.copy(papelGlobal = PapelGlobal.ADMIN))
        val vinculo = papel?.let { vinculos.vincular(u.id!!, cond!!.id!!, setOf(it)) }
        if (unidade != null) vinculos.associarApartamento(vinculo!!.id!!, unidade.id!!, TipoOcupacao.LOCATARIO)
        val login = executar("POST", "/auth/login", null, """{"email":"$email","senha":"$senha"}""")
        assertEquals(200, login.status)
        return login.contentAsString.trim('"') to vinculo?.id
    }

    @BeforeAll
    fun iniciar() {
        mvc = MockMvcBuilders.webAppContextSetup(web).addFilters<DefaultMockMvcBuilder>(seguranca).build()
        fun cond(nome: String, cnpj: String) = condominios.save(Condominio(nome = nome, cnpj = cnpj,
            rua = "Rua", bairro = "Centro", cidade = "SP", numero = 1, fusoHorario = "America/Sao_Paulo"))
        a = cond("Norte", "31000000000001")
        b = cond("Sul", "32000000000002")
        fun apt(c: Condominio, n: Int) = apartamentos.save(Apartamento(condominio = c, bloco = "A",
            numero = n, andar = "1", interfone = n.toString()))
        ap = apt(a, 101)
        vizinho = apt(a, 102)
        apB = apt(b, 101)
        morador = conta(PapelCondominio.MORADOR, a, ap).first
        outro = conta(PapelCondominio.MORADOR, a, vizinho).first
        portaria = conta(PapelCondominio.PORTARIA, a).first
        sindico = conta(PapelCondominio.SINDICO, a).first
        moradorB = conta(PapelCondominio.MORADOR, b, apB).first
        admin = conta(global = true).first
        semVinculo = conta().first
    }

    private fun executar(metodo: String, caminho: String, token: String?, corpo: String? = null) =
        mvc.perform(request(HttpMethod.valueOf(metodo), caminho).contentType("application/json").also {
            if (token != null) it.header("Authorization", "Bearer $token")
            if (corpo != null) it.content(corpo)
        }).andReturn().response

    private fun http(status: Int, metodo: String, caminho: String, token: String, corpo: String? = null): JsonNode {
        val r = executar(metodo, caminho, token, corpo)
        assertEquals(status, r.status, "$metodo $caminho")
        return json.readTree(r.contentAsByteArray.takeIf { it.isNotEmpty() } ?: "null".toByteArray())
    }

    private fun pessoaJson(doc: String = UUID.randomUUID().toString().take(16)) =
        """{"nome":"Pessoa visitante","documento":"$doc","foto":"foto-teste.jpg"}"""

    private fun pessoa(rota: String = base, token: String = morador, doc: String = UUID.randomUUID().toString().take(16)) =
        http(201, "POST", "$rota/visitantes", token, pessoaJson(doc))["id"].asLong()

    private fun pedido(p: Long, unidade: Apartamento, periodo: String = "") =
        """{"visitanteId":$p,"apartamentoId":${unidade.id}$periodo}"""

    private fun visita(p: Long = pessoa(), unidade: Apartamento = ap, token: String = morador, periodo: String = "") =
        http(201, "POST", "$base/visitas", token, pedido(p, unidade, periodo))

    @Test
    fun edicaoEExclusaoLogicaPreservamAutoriaERegistro() {
        val id = pessoa()
        val alvo = "$base/visitantes/$id"
        val antes = visitantes.findById(id).orElseThrow()
        val doc = "E" + UUID.randomUUID().toString().take(12)
        http(200, "PUT", alvo, morador,
            """{"nome":" Nome novo ","documento":"$doc","telefone":"11999990000","email":"v@example.test"}""")
        val depois = visitantes.findById(id).orElseThrow()
        assertEquals(listOf("Nome novo", doc, "11999990000", "v@example.test", null),
            listOf(depois.nome, depois.documento, depois.telefone, depois.email, depois.foto))
        assertEquals(antes.cadastradoPor!!.id, depois.cadastradoPor!!.id)
        assertEquals(antes.condominio.id, depois.condominio.id)
        assertEquals(antes.dataRegistro, depois.dataRegistro)
        assertTrue(depois.active)
        val total = visitantes.count()
        http(200, "DELETE", alvo, morador)
        val apagado = visitantes.findById(id).orElseThrow()
        assertFalse(apagado.active)
        assertEquals("Nome novo", apagado.nome)
        assertEquals(total, visitantes.count())
    }

    @Test
    fun cadastroDuplicidadeEdicaoBuscaEArquivamento() {
        val doc = "V" + UUID.randomUUID().toString().take(12)
        val id = pessoa(doc = doc)
        pessoa(baseB, moradorB, doc)
        http(409, "POST", "$base/visitantes", morador, pessoaJson(doc))
        val alvo = "$base/visitantes/$id"
        assertEquals("Cadastrado", http(200, "GET", alvo, morador)["situacao"].asString())
        assertEquals(id, http(200, "GET", "$base/visitantes?q=$doc", morador).single()["id"].asLong())
        assertTrue(http(200, "GET", "$base/visitantes?q=$doc", outro).isEmpty)
        http(403, "GET", alvo, outro)
        http(403, "PUT", alvo, outro, pessoaJson(doc))
        http(403, "DELETE", alvo, outro)
        val outroId = pessoa()
        http(409, "PUT", "$base/visitantes/$outroId", morador, pessoaJson(doc))
        val editado = http(200, "PUT", alvo, morador, pessoaJson(doc).replace("Pessoa visitante", "Nome corrigido"))
        assertEquals("Nome corrigido", editado["nome"].asString())
        http(200, "DELETE", alvo, morador)
        http(404, "GET", alvo, portaria)
        http(404, "POST", "$base/visitas", morador, pedido(id, ap))
        http(400, "POST", "$base/visitantes", morador, """{"nome":" ","documento":"1"}""")
    }

    @Test
    fun isolamentoEmTodosOsEndpoints() {
        val p = pessoa(baseB, moradorB)
        val v = http(201, "POST", "$baseB/visitas", moradorB, pedido(p, apB))
        val id = v["id"].asLong()
        val rotas = listOf(
            Triple("GET", "/visitantes", null), Triple("GET", "/visitantes/$p", null),
            Triple("POST", "/visitantes", pessoaJson()), Triple("PUT", "/visitantes/$p", pessoaJson()),
            Triple("DELETE", "/visitantes/$p", null), Triple("GET", "/visitas", null),
            Triple("GET", "/visitas/esperadas", null), Triple("GET", "/visitas/$id", null),
            Triple("POST", "/visitas", pedido(p, apB)), Triple("POST", "/visitas/$id/cancelar", "{}"),
            Triple("POST", "/visitas/$id/recusar", """{"motivo":"teste"}"""), Triple("POST", "/visitas/$id/autorizar", null),
            Triple("POST", "/visitas/$id/entrada", null), Triple("POST", "/visitas/$id/saida", null)
        )
        for (quem in listOf(morador, portaria, sindico, semVinculo, admin)) {
            for ((metodo, rota, corpo) in rotas) http(403, metodo, baseB + rota, quem, corpo)
        }
        for (quem in listOf(portaria, sindico)) {
            for ((metodo, rota, corpo) in rotas.filter { it.second.contains("/$id") || it.second == "/visitantes/$p" }) {
                val operacional = listOf("/autorizar", "/entrada", "/saida", "/recusar").any(rota::endsWith)
                http(if (operacional && quem == sindico) 403 else 404, metodo, base + rota, quem, corpo)
            }
            assertFalse(http(200, "GET", "$base/visitantes", quem).any { it["id"].asLong() == p })
            assertFalse(http(200, "GET", "$base/visitas", quem).any { it["id"].asLong() == id })
            assertFalse(http(200, "GET", "$base/visitas/esperadas", quem).any { it["id"].asLong() == id })
        }
        for (quem in listOf(morador, portaria, sindico)) {
            http(404, "POST", "$base/visitas", quem, pedido(p, ap))
            http(404, "POST", "$base/visitas", quem, pedido(pessoa(), apB))
        }
        val legado = "/api/visitantes"
        for (quem in listOf(morador, portaria, sindico, admin, semVinculo)) {
            http(403, "GET", legado, quem)
            http(403, "GET", "$legado/$p", quem)
            http(403, "GET", "$legado/busca/Pessoa", quem)
            http(403, "POST", legado, quem, pessoaJson())
            http(403, "PUT", "$legado/$p", quem, pessoaJson())
            http(403, "DELETE", "$legado/$p", quem)
        }
    }

    @Test
    fun visibilidadeDasUnidadesAutoriaECancelamento() {
        val p = pessoa()
        val v = visita(p)
        val id = v["id"].asLong()
        assertFalse(v.has("codigo"), "o fluxo não usa código de visita")
        assertEquals(24, Duration.between(Instant.parse(v["inicioPrevisto"].asString()),
            Instant.parse(v["fimPrevisto"].asString())).toHours())
        http(403, "POST", "$base/visitas", morador, pedido(p, vizinho))
        http(403, "POST", "$base/visitas", outro, pedido(p, vizinho))
        http(403, "GET", "$base/visitas/$id", outro)
        http(403, "POST", "$base/visitas/$id/cancelar", outro)
        assertTrue(http(200, "GET", "$base/visitas?visitanteId=$p", outro).isEmpty)
        assertFalse(http(200, "GET", "$base/visitas/$id", portaria).has("codigo"))
        assertFalse(http(200, "GET", "$base/visitas/$id", sindico).has("codigo"))
        http(403, "POST", "$base/visitas/$id/cancelar", portaria)
        val doVizinho = visita(p, vizinho, sindico)
        val atualVizinho = http(200, "GET", "$base/visitantes/$p", outro)
        assertEquals(doVizinho["id"], atualVizinho["visitaAtualId"])
        assertEquals(id, http(200, "GET", "$base/visitantes/$p", morador)["visitaAtualId"].asLong())
        http(200, "POST", "$base/visitas/${doVizinho["id"]}/cancelar", outro)
        val cancelada = http(200, "POST", "$base/visitas/$id/cancelar", morador, """{"motivo":"Desistência"}""")
        assertEquals("CANCELADA", cancelada["status"].asString())
        assertEquals("Desistência", cancelada["motivo"].asString())
        http(403, "GET", "$base/visitas/esperadas", morador)
        for (acao in listOf("autorizar", "entrada", "saida", "recusar")) {
            http(403, "POST", "$base/visitas/$id/$acao", morador, if (acao == "recusar") """{"motivo":"teste"}""" else null)
        }
    }

    @Test
    fun cicloCompletoSemCodigoMesmoComEntradasSimultaneas() {
        val p = pessoa()
        val v = visita(p)
        val id = v["id"].asLong()
        val alvo = "$base/visitas/$id"
        http(409, "POST", "$alvo/saida", portaria)
        http(409, "DELETE", "$base/visitantes/$p", morador)
        http(409, "POST", "$alvo/entrada", portaria)
        for (acao in listOf("autorizar", "entrada", "saida")) http(403, "POST", "$alvo/$acao", sindico)
        val liberada = http(200, "POST", "$alvo/autorizar", portaria)
        assertEquals("LIBERADA_PELA_PORTARIA", liberada["status"].asString())
        assertFalse(liberada.hasNonNull("entradaEm"))
        assertEquals("LIBERADA_PELA_PORTARIA", http(200, "GET", alvo, morador)["status"].asString())
        assertEquals("Liberado", http(200, "GET", "$base/visitantes/$p", morador)["situacao"].asString())
        assertTrue(http(200, "GET", "$base/visitas/esperadas", sindico).any { it["id"].asLong() == id })
        http(409, "POST", "$alvo/autorizar", portaria)
        http(409, "POST", "$alvo/cancelar", morador)
        http(409, "DELETE", "$base/visitantes/$p", morador)
        val pool = Executors.newFixedThreadPool(2)
        try {
            val inicio = CountDownLatch(1)
            val pedidos = List(2) { pool.submit<Int> { inicio.await(); executar("POST", "$alvo/entrada", portaria).status } }
            inicio.countDown()
            assertEquals(listOf(200, 409), pedidos.map { it.get(30, TimeUnit.SECONDS) }.sorted())
        } finally { pool.shutdownNow() }
        val entrou = http(200, "GET", alvo, portaria)
        assertTrue(entrou.hasNonNull("entradaEm"))
        http(409, "DELETE", "$base/visitantes/$p", morador)
        http(409, "POST", "$alvo/cancelar", sindico)
        http(409, "POST", "$alvo/recusar", portaria, """{"motivo":"teste"}""")
        val finalizada = http(200, "POST", "$alvo/saida", portaria)
        assertEquals("FINALIZADA", finalizada["status"].asString())
        assertTrue(finalizada.hasNonNull("saidaEm"))
        val registro = visitas.findByIdAndCondominioId(id, a.id!!)!!
        assertEquals(registro.entradaRegistradaPor!!.id, registro.saidaRegistradaPor!!.id)
        assertNotEquals(registro.autorizadoPor.id, registro.entradaRegistradaPor!!.id)
        assertEquals("Saiu", http(200, "GET", "$base/visitantes/$p", morador)["situacao"].asString())
        http(200, "DELETE", "$base/visitantes/$p", morador)
        assertEquals("FINALIZADA", http(200, "GET", alvo, sindico)["status"].asString())
    }

    @Test
    fun porteiroPodeRecusarDepoisDeAutorizarEAutorizacaoVenceComOPeriodo() {
        val recusada = visita()
        val alvo = "$base/visitas/${recusada["id"]}"
        http(200, "POST", "$alvo/autorizar", portaria)
        val resposta = http(200, "POST", "$alvo/recusar", portaria, """{"motivo":"Pessoa diferente"}""")
        assertEquals("RECUSADA", resposta["status"].asString())
        http(409, "POST", "$alvo/entrada", portaria)

        val vencida = visita()
        val outra = "$base/visitas/${vencida["id"]}"
        http(200, "POST", "$outra/autorizar", portaria)
        jdbc.update("update visitas set inicio_previsto=?, fim_previsto=? where id=?",
            java.sql.Timestamp.from(Instant.now().minusSeconds(120)),
            java.sql.Timestamp.from(Instant.now().minusSeconds(60)), vencida["id"].asLong())
        assertEquals("EXPIRADA", http(200, "GET", outra, portaria)["status"].asString())
        http(409, "POST", "$outra/entrada", portaria)
    }

    @Test
    fun todasAsAcoesSobreEstadosTerminaisSaoConflitos() {
        for (estado in listOf("CANCELADA", "RECUSADA", "FINALIZADA", "EXPIRADA")) {
            val v = visita()
            val id = v["id"].asLong()
            val alvo = "$base/visitas/$id"
            when (estado) {
                "CANCELADA" -> http(200, "POST", "$alvo/cancelar", sindico)
                "RECUSADA" -> {
                    http(400, "POST", "$alvo/recusar", portaria, """{"motivo":"  "}""")
                    http(200, "POST", "$alvo/recusar", portaria, """{"motivo":"Identidade divergente"}""")
                    val visitante = "$base/visitantes/${v["visitante"]["id"].asLong()}"
                    assertEquals("Recusada", http(200, "GET", visitante, morador)["situacao"].asString())
                }
                "FINALIZADA" -> {
                    http(200, "POST", "$alvo/autorizar", portaria)
                    val entrada = http(200, "POST", "$alvo/entrada", portaria)
                    assertEquals("Pessoa visitante", entrada["nome"].asString())
                    http(200, "POST", "$alvo/saida", portaria)
                }
                "EXPIRADA" -> jdbc.update("update visitas set inicio_previsto=?, fim_previsto=? where id=?",
                    java.sql.Timestamp.from(Instant.now().minusSeconds(120)),
                    java.sql.Timestamp.from(Instant.now().minusSeconds(60)), id)
            }
            assertEquals(estado, http(200, "GET", alvo, sindico)["status"].asString())
            assertTrue(http(200, "GET", "$base/visitas?status=$estado", sindico).any { it["id"].asLong() == id })
            http(409, "POST", "$alvo/autorizar", portaria)
            http(409, "POST", "$alvo/entrada", portaria)
            http(409, "POST", "$alvo/saida", portaria)
            http(409, "POST", "$alvo/cancelar", sindico)
            http(409, "POST", "$alvo/recusar", portaria, """{"motivo":"teste"}""")
        }
    }

    @Test
    fun agendaConsideraFusoIntersecaoEFiltros() {
        val zona = ZoneId.of(a.fusoHorario)
        val dia = LocalDate.now(zona).plusDays(3)
        val meiaNoite = dia.atStartOfDay(zona).toInstant()
        val amanha = dia.plusDays(1).atStartOfDay(zona).toInstant()
        fun periodo(de: Instant, ate: Instant) = ""","inicioPrevisto":"$de","fimPrevisto":"$ate"""".trimEnd()
        val p = pessoa()
        fun agendar(de: Instant, ate: Instant) = visita(p, periodo = periodo(de, ate))
        val cruza = agendar(meiaNoite.minusSeconds(60), meiaNoite.plusSeconds(60))
        val anterior = agendar(meiaNoite.minusSeconds(3600), meiaNoite)
        val posterior = agendar(amanha, amanha.plusSeconds(60))
        val cancelada = agendar(meiaNoite, amanha)
        http(200, "POST", "$base/visitas/${cancelada["id"]}/cancelar", morador)
        val lista = http(200, "GET", "$base/visitas/esperadas?data=$dia", portaria)
        val item = lista.single { it["id"] == cruza["id"] }
        assertEquals(p, item["visitanteId"].asLong())
        assertEquals("foto-teste.jpg", item["foto"].asString())
        assertEquals("A 101", item["unidade"].asString())
        assertEquals(cruza["autorizadoPor"], item["autorizadoPor"])
        assertFalse(item.has("codigo"))
        assertFalse(item.has("documento"))
        for (v in listOf(anterior, posterior, cancelada)) assertFalse(lista.any { it["id"] == v["id"] })
        val filtro = "status=AUTORIZADA&apartamentoId=${ap.id}&visitanteId=$p&de=$meiaNoite&ate=$amanha"
        assertEquals(cruza["id"], http(200, "GET", "$base/visitas?$filtro", morador).single()["id"])
        http(409, "POST", "$base/visitas/${cruza["id"]}/autorizar", portaria)
        http(409, "POST", "$base/visitas/${cruza["id"]}/entrada", portaria)
        http(400, "POST", "$base/visitas", morador, pedido(p, ap, periodo(amanha, meiaNoite)))
        http(400, "POST", "$base/visitas", morador, pedido(p, ap, periodo(Instant.EPOCH, Instant.EPOCH.plusSeconds(1))))
        http(400, "GET", "$base/visitas?de=$amanha&ate=$meiaNoite", morador)
    }

    @Test
    fun suspensaoMesmoJwtERegistroHistoricoSemDono() {
        val (token, vinculo) = conta(PapelCondominio.PORTARIA, a)
        http(200, "GET", "$base/visitas/esperadas", token)
        vinculos.suspender(vinculo!!)
        http(403, "GET", "$base/visitas/esperadas", token)
        http(403, "POST", "$base/visitantes", token, pessoaJson())
        jdbc.update("""insert into visitantes (nome,documento,active,data_registro,visita_autorizada)
            values ('Acervo antigo','LEGADO-V1',true,CURRENT_TIMESTAMP,true)""")
        val id = jdbc.queryForObject("select id from visitantes where documento='LEGADO-V1'", Long::class.java)!!
        for ((rota, quem) in listOf(base to sindico, baseB to moradorB)) {
            http(404, "GET", "$rota/visitantes/$id", quem)
            assertTrue(http(200, "GET", "$rota/visitantes?q=LEGADO-V1", quem).isEmpty)
        }
    }
}
