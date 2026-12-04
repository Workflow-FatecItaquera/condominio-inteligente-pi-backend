package com.example.condominio

import com.example.condominio.model.*
import com.example.condominio.repository.*
import com.example.condominio.security.Permissao
import com.example.condominio.service.AutorizacaoCondominioService
import com.example.condominio.service.UsuarioService
import com.example.condominio.service.VinculoService
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.math.BigDecimal
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:isolamento;MODE=MySQL;DB_CLOSE_DELAY=-1"
])
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Import(IsolamentoMultiTenantTests.SondaController::class)
class IsolamentoMultiTenantTests {

    /** Representa um módulo novo, com rotas aninhadas no condomínio. */
    @RestController
    class SondaController(
        private val autorizacao: AutorizacaoCondominioService,
        private val apartamentos: ApartamentoRepository
    ) {
        @GetMapping("/api/condominios/{cid}/sonda/livre")
        fun livre(@PathVariable("cid") cid: Long) = "ok $cid"

        @PostMapping("/api/condominios/{cid}/sonda")
        fun criar(@PathVariable("cid") cid: Long) = "criado em $cid"

        @GetMapping("/api/condominios/{cid}/sonda/portao")
        fun portao(@PathVariable("cid") cid: Long): String {
            autorizacao.exigir(cid, Permissao.OPERAR_PORTAO)
            return "ok"
        }

        @GetMapping("/api/condominios/{cid}/sonda/unidades/{id}")
        fun unidade(@PathVariable("cid") cid: Long, @PathVariable("id") id: Long): String {
            autorizacao.exigirNaUnidade(cid, apartamentos.findById(id).orElseThrow(), Permissao.AUTORIZAR_VISITAS)
            return "ok"
        }
    }

    @Value("\${local.server.port}") private var porta: Int = 0
    @Autowired private lateinit var usuarioService: UsuarioService
    @Autowired private lateinit var vinculoService: VinculoService
    @Autowired private lateinit var usuarios: UsuarioRepository
    @Autowired private lateinit var condominios: CondominioRepository
    @Autowired private lateinit var apartamentos: ApartamentoRepository
    @Autowired private lateinit var areas: AreaComumRepository
    @Autowired private lateinit var encomendas: EncomendaRepository
    @Autowired private lateinit var cobrancas: CobrancaCondominialRepository
    @Autowired private lateinit var vinculos: VinculoCondominioRepository
    @Autowired private lateinit var ocupacoes: VinculoApartamentoRepository

    private val http = HttpClient.newHttpClient()
    private val senha = UUID.randomUUID().toString()
    private var sequencia = 10

    private class Pessoa(val id: Long, val token: String)
    private class Ambiente(
        val condominio: Condominio, val a101: Apartamento, val a102: Apartamento, val area: AreaComum,
        val encomenda101: Encomenda, val encomenda102: Encomenda,
        val cobranca101: CobrancaCondominial, val cobranca102: CobrancaCondominial
    ) {
        val id get() = condominio.id!!
    }

    private lateinit var norte: Ambiente
    private lateinit var sul: Ambiente
    private lateinit var sindicoNorte: Pessoa
    private lateinit var sindicoSul: Pessoa
    private lateinit var porteiroNorte: Pessoa
    private lateinit var moradorNorte: Pessoa
    private lateinit var moradorSul: Pessoa
    private lateinit var duplo: Pessoa
    private lateinit var semVinculo: Pessoa
    private lateinit var admin: Pessoa

    private fun chamar(metodo: String, caminho: String, quem: Pessoa? = null, corpo: String? = null): HttpResponse<String> {
        val pedido = HttpRequest.newBuilder(URI.create("http://localhost:$porta$caminho"))
            .header("Content-Type", "application/json")
            .method(metodo, corpo?.let { HttpRequest.BodyPublishers.ofString(it) } ?: HttpRequest.BodyPublishers.noBody())
        quem?.let { pedido.header("Authorization", "Bearer ${it.token}") }
        return http.send(pedido.build(), HttpResponse.BodyHandlers.ofString())
    }

    private fun status(metodo: String, caminho: String, quem: Pessoa, corpo: String? = null) =
        chamar(metodo, caminho, quem, corpo).statusCode()

    private fun ids(caminho: String, quem: Pessoa): Set<Long> {
        val resposta = chamar("GET", caminho, quem)
        assertEquals(200, resposta.statusCode(), "GET $caminho: ${resposta.body()}")
        return Regex("\\{\"id\":(\\d+)").findAll(resposta.body()).map { it.groupValues[1].toLong() }.toSet()
    }

    private fun pessoa(nome: String): Pessoa {
        val numero = sequencia++
        val email = "$nome$numero@example.test"
        assertTrue(usuarioService.cadastrar(Usuario(nome = nome, cpf = "700000000$numero", email = email, senha = senha)))
        val login = chamar("POST", "/auth/login", corpo = """{"email":"$email","senha":"$senha"}""")
        assertEquals(200, login.statusCode())
        return Pessoa(usuarios.findByEmail(email)!!.id!!, login.body())
    }

    private fun ambiente(nome: String, cnpj: String): Ambiente {
        val condominio = condominios.save(
            Condominio(nome = nome, rua = "Rua", numero = 1, bairro = "Centro", cidade = "SP", cnpj = cnpj,
                statusVerificacao = StatusVerificacao.VERIFICADO)
        )
        fun unidade(numero: Int) = apartamentos.save(
            Apartamento(condominio = condominio, bloco = "A", numero = numero, andar = "1", interfone = "$numero")
        )
        val a101 = unidade(101)
        val a102 = unidade(102)
        val area = areas.save(AreaComum(condominio = condominio, nome = "Salão $nome", tipo = "Festa", capacidade = 20))
        fun encomenda(ap: Apartamento) = encomendas.save(
            Encomenda(apartamento = ap, descricao = "Caixa", codigo = "$nome-${ap.numero}", status = "Na portaria")
        )
        fun cobranca(ap: Apartamento) = cobrancas.save(
            CobrancaCondominial(apartamento = ap, competencia = "12/2026", descricao = "Taxa", valor = BigDecimal.TEN)
        )
        return Ambiente(condominio, a101, a102, area, encomenda(a101), encomenda(a102), cobranca(a101), cobranca(a102))
    }

    private fun membro(nome: String, onde: Ambiente, papel: PapelCondominio): Pair<Pessoa, VinculoCondominio> {
        val pessoa = pessoa(nome)
        return pessoa to vinculoService.vincular(pessoa.id, onde.id, setOf(papel))
    }

    @BeforeAll
    fun preparar() {
        norte = ambiente("Norte", "11111111000111")
        sul = ambiente("Sul", "22222222000122")
        sindicoNorte = membro("sindiconorte", norte, PapelCondominio.SINDICO).first
        sindicoSul = membro("sindicosul", sul, PapelCondominio.SINDICO).first
        porteiroNorte = membro("porteironorte", norte, PapelCondominio.PORTARIA).first
        val (mn, vinculoMn) = membro("moradornorte", norte, PapelCondominio.MORADOR)
        vinculoService.associarApartamento(vinculoMn.id!!, norte.a101.id!!, TipoOcupacao.PROPRIETARIO, true)
        moradorNorte = mn
        val (ms, vinculoMs) = membro("moradorsul", sul, PapelCondominio.MORADOR)
        vinculoService.associarApartamento(vinculoMs.id!!, sul.a101.id!!, TipoOcupacao.LOCATARIO, true)
        moradorSul = ms
        duplo = membro("duplo", norte, PapelCondominio.MORADOR).first
        vinculoService.vincular(duplo.id, sul.id, setOf(PapelCondominio.SINDICO))
        semVinculo = pessoa("semvinculo")
        val administrador = pessoa("administrador")
        usuarios.save(usuarios.findById(administrador.id).get().copy(papelGlobal = PapelGlobal.ADMIN))
        admin = administrador
    }

    private fun condominioJson(nome: String, cnpj: String) =
        """{"nome":"$nome","rua":"Rua","numero":1,"bairro":"Centro","cidade":"SP","cnpj":"$cnpj"}"""

    private fun unidadeJson(onde: Ambiente, numero: Int) =
        """{"condominioId":${onde.id},"bloco":"A","numero":$numero,"andar":"1","interfone":"1"}"""

    private fun reservaJson(usuario: Pessoa, onde: Ambiente): String {
        val inicio = LocalDateTime.now().plusDays(3).withNano(0)
        return """{"usuarioId":${usuario.id},"areaComumId":${onde.area.id},"inicio":"$inicio","fim":"${inicio.plusHours(2)}","motivo":"Festa"}"""
    }

    @Test
    fun contaSemVinculoNaoAlcancaDadosDeCondominio() {
        listOf("condominios", "apartamentos", "areascomuns", "encomendas", "ocorrencias", "reservas").forEach {
            assertEquals(emptySet<Long>(), ids("/api/$it", semVinculo), it)
        }
        assertEquals(404, status("GET", "/api/condominios/${norte.id}", semVinculo))
        assertEquals(403, status("GET", "/api/visitantes", semVinculo))
        assertEquals(403, status("GET", "/api/cobrancas", semVinculo))
        assertEquals(403, status("POST", "/api/ocorrencias", semVinculo,
            """{"condominioId":${norte.id},"descricao":"Lâmpada queimada","categoria":"Luz","status":"Aberta"}"""))
        assertEquals(403, status("GET", "/api/condominios/${norte.id}/sonda/livre", semVinculo))
    }

    @Test
    fun sindicoSoEnxergaEAlteraOProprioCondominio() {
        assertEquals(setOf(norte.id), ids("/api/condominios", sindicoNorte))
        val unidades = ids("/api/apartamentos", sindicoNorte)
        assertTrue(unidades.containsAll(setOf(norte.a101.id!!, norte.a102.id!!)))
        assertFalse(sul.a101.id!! in unidades)
        assertEquals(404, status("GET", "/api/apartamentos/${sul.a101.id}", sindicoNorte))
        assertEquals(404, status("GET", "/api/condominios/${sul.id}", sindicoNorte))
        assertEquals(404, status("PUT", "/api/condominios/${sul.id}", sindicoNorte, condominioJson("Invadido", "22222222000122")))
        assertEquals(200, status("PUT", "/api/condominios/${norte.id}", sindicoNorte, condominioJson("Norte", "11111111000111")))
        assertEquals(StatusVerificacao.VERIFICADO, condominios.findById(norte.id).get().statusVerificacao)
        assertEquals(403, status("POST", "/api/apartamentos", sindicoNorte, unidadeJson(sul, 900)))
        assertEquals(201, status("POST", "/api/apartamentos", sindicoNorte, unidadeJson(norte, 901)))
        assertEquals(409, status("POST", "/api/apartamentos", sindicoNorte, unidadeJson(norte, 901)))
        assertEquals(400, status("PUT", "/api/apartamentos/${norte.a102.id}", sindicoNorte, unidadeJson(sul, 902)))
        assertEquals(404, status("DELETE", "/api/areascomuns/${sul.area.id}", sindicoNorte))
        assertTrue(areas.findById(sul.area.id!!).get().active)
    }

    @Test
    fun moradorAlcancaSomenteAPropriaUnidade() {
        assertEquals(setOf(norte.encomenda101.id!!), ids("/api/encomendas", moradorNorte))
        assertEquals(404, status("GET", "/api/encomendas/${norte.encomenda102.id}", moradorNorte))
        assertEquals(404, status("GET", "/api/encomendas/${sul.encomenda101.id}", moradorNorte))
        assertEquals(emptySet<Long>(), ids("/api/encomendas", duplo).intersect(setOf(norte.encomenda101.id!!)))
        assertEquals(setOf(norte.cobranca101.id!!), ids("/api/cobrancas", moradorNorte))
        assertEquals(404, status("GET", "/api/cobrancas/${norte.cobranca102.id}", moradorNorte))
        assertEquals(403, status("GET", "/api/despesas", moradorNorte))
        assertEquals(200, status("GET", "/api/condominios/${norte.id}/sonda/unidades/${norte.a101.id}", moradorNorte))
        assertEquals(403, status("GET", "/api/condominios/${norte.id}/sonda/unidades/${norte.a102.id}", moradorNorte))
        assertEquals(404, status("GET", "/api/condominios/${norte.id}/sonda/unidades/${sul.a101.id}", moradorNorte))
    }

    @Test
    fun reservaNaoPermiteFalsificarAutorNemCruzarCondominio() {
        assertEquals(403, status("POST", "/api/reservas", moradorNorte, reservaJson(duplo, norte)))
        assertEquals(403, status("POST", "/api/reservas", moradorNorte, reservaJson(moradorNorte, sul)))
        assertEquals(201, status("POST", "/api/reservas", moradorNorte, reservaJson(moradorNorte, norte)))
        val minhas = ids("/api/reservas", moradorNorte)
        assertEquals(1, minhas.size)
        assertTrue(ids("/api/reservas", sindicoNorte).containsAll(minhas))
        assertEquals(emptySet<Long>(), ids("/api/reservas", porteiroNorte), "a portaria não consulta reservas")
        assertEquals(emptySet<Long>(), ids("/api/reservas", sindicoSul).intersect(minhas))
        assertEquals(404, status("DELETE", "/api/reservas/${minhas.single()}", moradorSul))
    }

    @Test
    fun papelEmUmCondominioNaoValeNoOutro() {
        assertEquals(403, status("PUT", "/api/condominios/${norte.id}", duplo, condominioJson("Norte", "11111111000111")))
        assertEquals(200, status("PUT", "/api/condominios/${sul.id}", duplo, condominioJson("Sul", "22222222000122")))
        assertEquals(403, status("POST", "/api/apartamentos", duplo, unidadeJson(norte, 903)))
        assertEquals(setOf(sul.cobranca101.id!!, sul.cobranca102.id!!), ids("/api/cobrancas", duplo))
    }

    @Test
    fun pagamentoUsaOResponsavelDaSessao() {
        fun corpo(cobranca: CobrancaCondominial, autor: Pessoa) =
            """{"cobrancaId":${cobranca.id},"valor":10,"dataPagamento":"${LocalDate.now()}","formaPagamento":"PIX","confirmadoPorId":${autor.id}}"""
        assertEquals(403, status("POST", "/api/pagamentos", sindicoNorte, corpo(norte.cobranca101, moradorNorte)))
        assertEquals(403, status("POST", "/api/pagamentos", sindicoNorte, corpo(sul.cobranca101, sindicoNorte)))
        assertEquals(201, status("POST", "/api/pagamentos", sindicoNorte, corpo(norte.cobranca101, sindicoNorte)))
        assertEquals(emptySet<Long>(), ids("/api/pagamentos", sindicoSul))
    }

    @Test
    fun portariaOperaSoNoProprioCondominioEVeMenosDados() {
        fun encomenda(onde: Ambiente) =
            """{"apartamentoId":${onde.a102.id},"descricao":"Pacote","codigo":"P-${onde.id}","status":"Na portaria"}"""
        assertEquals(403, status("POST", "/api/encomendas", porteiroNorte, encomenda(sul)))
        assertEquals(201, status("POST", "/api/encomendas", porteiroNorte, encomenda(norte)))
        val membros = ids("/api/usuarios", porteiroNorte)
        assertTrue(moradorNorte.id in membros)
        assertFalse(moradorSul.id in membros)
        assertEquals(404, status("GET", "/api/usuarios/${moradorSul.id}", porteiroNorte))
        assertTrue(chamar("GET", "/api/usuarios/${moradorNorte.id}", porteiroNorte).body().contains("\"cpf\":\"\""))
        assertFalse(chamar("GET", "/api/usuarios/${moradorNorte.id}", sindicoNorte).body().contains("\"cpf\":\"\""))
        assertEquals(403, status("PUT", "/api/usuarios/${moradorNorte.id}", sindicoNorte,
            """{"nome":"Outro Nome","cpf":"70000000099"}"""))
    }

    @Test
    fun rotaAninhadaExigeVinculoEPermissao() {
        val portao = "/api/condominios/${norte.id}/sonda/portao"
        assertEquals(200, status("GET", portao, porteiroNorte))
        assertEquals(403, status("GET", portao, sindicoNorte))
        assertEquals(403, status("GET", portao, admin))
        assertEquals(403, status("GET", "/api/condominios/${sul.id}/sonda/portao", porteiroNorte))
        assertEquals(403, status("GET", "/api/condominios/${sul.id}/sonda/livre", sindicoNorte))
        assertEquals(200, status("GET", "/api/condominios/${norte.id}/sonda/livre", moradorNorte))
        assertEquals(401, chamar("GET", portao).statusCode())
        assertEquals(200, status("POST", "/api/condominios/${norte.id}/sonda", moradorNorte))
        assertEquals(403, status("POST", "/api/condominios/${sul.id}/sonda", moradorNorte))
    }

    @Test
    fun suspensaoRevogaOAcessoDeUmTokenAindaValido() {
        val (pessoa, vinculo) = membro("temporario", norte, PapelCondominio.PORTARIA)
        assertTrue(ids("/api/apartamentos", pessoa).isNotEmpty())
        vinculoService.suspender(vinculo.id!!)
        assertEquals(emptySet<Long>(), ids("/api/apartamentos", pessoa))
        assertEquals(403, status("GET", "/api/condominios/${norte.id}/sonda/portao", pessoa))
        vinculoService.reativar(vinculo.id!!)
        assertTrue(ids("/api/apartamentos", pessoa).isNotEmpty())
        vinculoService.encerrar(vinculo.id!!, "Fim do contrato")
        assertEquals(emptySet<Long>(), ids("/api/apartamentos", pessoa))
    }

    @Test
    fun integridadeDosVinculos() {
        val (pessoa, vinculo) = membro("integridade", norte, PapelCondominio.MORADOR)
        val id = vinculo.id!!
        assertEquals(id, vinculoService.vincular(pessoa.id, norte.id, setOf(PapelCondominio.MORADOR)).id)
        assertThrows(DataIntegrityViolationException::class.java) {
            vinculos.saveAndFlush(VinculoCondominio(usuario = vinculo.usuario, condominio = norte.condominio))
        }
        assertThrows(ResponseStatusException::class.java) {
            vinculoService.associarApartamento(id, sul.a101.id!!, TipoOcupacao.DEPENDENTE)
        }
        assertThrows(Exception::class.java) {
            ocupacoes.saveAndFlush(VinculoApartamento(vinculo = vinculo, apartamento = sul.a101))
        }
        val primeira = vinculoService.associarApartamento(id, norte.a102.id!!, TipoOcupacao.DEPENDENTE)
        assertThrows(DataIntegrityViolationException::class.java) {
            ocupacoes.saveAndFlush(VinculoApartamento(vinculo = vinculo, apartamento = norte.a102))
        }
        vinculoService.encerrarOcupacao(primeira.id!!)
        vinculoService.associarApartamento(id, norte.a102.id!!, TipoOcupacao.DEPENDENTE)
        assertEquals(2, ocupacoes.findAllByVinculoId(id).size)
        assertTrue(ocupacoes.findById(primeira.id!!).get().fimEm!!.isBefore(Instant.now().plusSeconds(1)))

        val sindico = vinculos.findByUsuarioIdAndCondominioId(sindicoNorte.id, norte.id)!!
        assertThrows(ResponseStatusException::class.java) {
            vinculoService.revogarPapel(sindico.id!!, PapelCondominio.SINDICO)
        }
    }

    @Test
    fun sindicoDefinePapelDeMembroApenasNoProprioCondominio() {
        val (pessoa, _) = membro("promovido", sul, PapelCondominio.MORADOR)
        val rota = "/api/usuarios/${pessoa.id}/papeis"
        val portaria = """{"papel":"PORTARIA","condominioId":${sul.id}}"""
        assertEquals(403, status("PUT", rota, admin, portaria))
        assertEquals(403, status("PUT", rota, sindicoNorte, portaria))
        assertEquals(400, status("PUT", rota, duplo, """{"papel":"ADMIN","condominioId":${sul.id}}"""))
        assertEquals(400, status("PUT", rota, duplo, """{"papel":"PORTARIA"}"""))
        assertEquals(200, status("PUT", rota, duplo, portaria))
        assertEquals(setOf(sul.id), ids("/api/condominios", pessoa))
    }

}
