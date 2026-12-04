package com.example.condominio

import com.example.condominio.model.*
import com.example.condominio.repository.AreaComumRepository
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import java.time.LocalDate
import java.time.LocalDateTime

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:cadastros;MODE=MySQL;DB_CLOSE_DELAY=-1"
])
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CadastrosDoCondominioTests : ApoioDeTeste() {

    @Autowired private lateinit var areas: AreaComumRepository

    private lateinit var norte: Condominio
    private lateinit var sul: Condominio
    private lateinit var n101: Apartamento
    private lateinit var s101: Apartamento
    private lateinit var areaNorte: AreaComum
    private lateinit var areaSul: AreaComum
    private lateinit var sindico: Pessoa
    private lateinit var porteiro: Pessoa
    private lateinit var morador: Pessoa
    private lateinit var antigoAdmin: Pessoa
    /** Síndico dos dois condomínios: é quem precisa do condomínio em uso para não misturar listagens. */
    private lateinit var duplo: Pessoa

    @BeforeAll
    fun preparar() {
        norte = condominio("Cadastro Norte", "33000000000101")
        sul = condominio("Cadastro Sul", "33000000000102")
        n101 = unidade(norte, 101)
        s101 = unidade(sul, 101)
        areaNorte = areas.save(AreaComum(condominio = norte, nome = "Salão Norte", tipo = "Festa", capacidade = 30))
        areaSul = areas.save(AreaComum(condominio = sul, nome = "Salão Sul", tipo = "Festa", capacidade = 30))
        sindico = membro("sindico-c", norte, PapelCondominio.SINDICO)
        porteiro = membro("porteiro-c", norte, PapelCondominio.PORTARIA)
        morador = membro("morador-c", norte, PapelCondominio.MORADOR, n101)
        duplo = membro("duplo-c", norte, PapelCondominio.SINDICO)
        vinculoService.vincular(duplo.id, sul.id!!, setOf(PapelCondominio.SINDICO))
        antigoAdmin = contaDeAntigoAdministrador()
    }

    private fun emUso(condominio: Condominio) = mapOf("X-Condominio" to condominio.id.toString())

    private fun listar(caminho: String, quem: Pessoa, condominio: Condominio? = null): Set<Long> {
        val resposta = chamar("GET", caminho, quem, cabecalhos = condominio?.let(::emUso).orEmpty())
        assertEquals(200, resposta.status, "GET $caminho: ${resposta.corpo}")
        return resposta.json.map { it.get("id").asLong() }.toSet()
    }

    private fun ciclo(
        caminho: String, quemGrava: Pessoa, novo: String, alterado: String,
        quemExclui: Pessoa = quemGrava, confere: Pair<String, String>
    ) {
        val antes = listar(caminho, quemGrava)
        val criacao = chamar("POST", caminho, quemGrava, novo)
        assertEquals(201, criacao.status, "POST $caminho: ${criacao.corpo}")
        val id = (listar(caminho, quemExclui) - antes).single()
        ler("$caminho/$id", quemExclui)
        val alteracao = chamar("PUT", "$caminho/$id", quemGrava, alterado)
        assertEquals(200, alteracao.status, "PUT $caminho/$id: ${alteracao.corpo}")
        assertEquals(confere.second, ler("$caminho/$id", quemExclui).get(confere.first).asText(), caminho)
        val exclusao = chamar("DELETE", "$caminho/$id", quemExclui)
        assertEquals(200, exclusao.status, "DELETE $caminho/$id: ${exclusao.corpo}")
        assertFalse(id in listar(caminho, quemExclui), caminho)
    }

    private fun reserva(area: AreaComum, quem: Pessoa, inicio: LocalDateTime, horas: Long = 2, motivo: String = "Festa") =
        """{"usuarioId":${quem.id},"areaComumId":${area.id},"inicio":"$inicio","fim":"${inicio.plusHours(horas)}","motivo":"$motivo"}"""

    private fun daqui(dias: Long) = LocalDateTime.now().plusDays(dias).withHour(10).withMinute(0).withSecond(0).withNano(0)

    @Test
    fun cicloCompletoDeCadaCadastroDoCondominio() {
        val hoje = LocalDate.now()
        val ontem = LocalDateTime.now().minusDays(1).withNano(0)
        fun unidadeJson(andar: String) = """{"condominioId":${norte.id},"bloco":"B","numero":501,"andar":"$andar","interfone":"501"}"""
        ciclo("/api/apartamentos", sindico, unidadeJson("5"), unidadeJson("6"), confere = "andar" to "6")
        fun areaJson(tipo: String) = """{"condominioId":${norte.id},"nome":"Quadra","tipo":"$tipo","capacidade":10}"""
        ciclo("/api/areascomuns", sindico, areaJson("Esporte"), areaJson("Lazer"), confere = "tipo" to "Lazer")
        ciclo("/api/reservas", sindico, reserva(areaNorte, sindico, daqui(20)),
            reserva(areaNorte, sindico, daqui(20), 3, "Reunião"), confere = "motivo" to "Reunião")
        fun encomenda(descricao: String) =
            """{"apartamentoId":${n101.id},"descricao":"$descricao","codigo":"CX1","recebidaEm":"$ontem","status":"Na portaria"}"""
        ciclo("/api/encomendas", porteiro, encomenda("Caixa pequena"), encomenda("Caixa grande"), sindico, "descricao" to "Caixa grande")
        fun ocorrencia(categoria: String) =
            """{"condominioId":${norte.id},"descricao":"Lâmpada queimada no hall","categoria":"$categoria","status":"Aberta"}"""
        ciclo("/api/ocorrencias", sindico, ocorrencia("Limpeza"), ocorrencia("Manutenção"), confere = "categoria" to "Manutenção")
        fun cobranca(descricao: String) =
            """{"apartamentoId":${n101.id},"competencia":"2026-12","descricao":"$descricao","valor":350.5,"vencimento":"$hoje"}"""
        ciclo("/api/cobrancas", sindico, cobranca("Taxa"), cobranca("Taxa revisada"), confere = "descricao" to "Taxa revisada")
        fun despesa(categoria: String) =
            """{"condominioId":${norte.id},"descricao":"Material","categoria":"$categoria","valor":90,"vencimento":"$hoje"}"""
        ciclo("/api/despesas", sindico, despesa("Limpeza"), despesa("Reparos"), confere = "categoria" to "Reparos")

        assertEquals(201, status("POST", "/api/cobrancas", sindico, cobranca("Origem")))
        val origem = listar("/api/cobrancas", sindico).max()
        fun pagamento(forma: String) =
            """{"cobrancaId":$origem,"valor":10,"dataPagamento":"$hoje","formaPagamento":"$forma","confirmadoPorId":${sindico.id}}"""
        ciclo("/api/pagamentos", sindico, pagamento("PIX"), pagamento("Boleto"), confere = "formaPagamento" to "Boleto")
    }

    @Test
    fun cicloCompletoDeCondominioEDeUsuario() {
        // Qualquer conta cadastra o próprio condomínio e, como síndico dele, altera e arquiva.
        val fundador = pessoa("fundador-c")
        fun condominioJson(nome: String) =
            """{"nome":"$nome","rua":"Rua","numero":1,"bairro":"Centro","cidade":"SP","cnpj":"33000000000199"}"""
        ciclo("/api/condominios", fundador, condominioJson("Provisório"), condominioJson("Definitivo"), confere = "nome" to "Definitivo")

        val nova = """{"nome":"Conta Criada","cpf":"90000000001","email":"criada@example.test","senha":"$senha"}"""
        assertEquals(403, status("POST", "/api/usuarios", porteiro, nova))
        assertEquals(403, status("POST", "/api/usuarios", morador, nova))
        assertEquals(201, status("POST", "/api/usuarios", sindico, nova))
        assertEquals(409, status("POST", "/api/usuarios", sindico, nova))
        assertEquals(400, status("POST", "/api/usuarios", sindico, """{"nome":"X","cpf":"1","email":"errado","senha":"$senha"}"""))

        // A conta é pessoal: somente a própria pessoa a altera e desativa.
        val criada = Pessoa(usuarios.findByEmail("criada@example.test")!!.id!!, "criada@example.test", entrar("criada@example.test").corpo)
        val edicao = """{"nome":"Conta Editada","cpf":"90000000001"}"""
        assertEquals(403, status("PUT", "/api/usuarios/${criada.id}", sindico, edicao))
        assertEquals(200, status("PUT", "/api/usuarios/${criada.id}", criada, edicao))
        assertEquals("Conta Editada", ler("/api/usuarios/me", criada).get("nome").asText())
        assertEquals(403, status("DELETE", "/api/usuarios/${criada.id}", sindico))
        assertEquals(200, status("DELETE", "/api/usuarios/${criada.id}", criada))
        assertEquals(401, entrar("criada@example.test").status)
    }

    @Test
    fun condominioEmUsoReduzAsListagensENuncaAmplia() {
        listOf("condominios", "apartamentos", "areascomuns").forEach { recurso ->
            val caminho = "/api/$recurso"
            val tudo = listar(caminho, duplo)
            val noNorte = listar(caminho, duplo, norte)
            val noSul = listar(caminho, duplo, sul)
            assertTrue(noNorte.isNotEmpty() && noSul.isNotEmpty(), recurso)
            assertTrue(noNorte.intersect(noSul).isEmpty(), recurso)
            assertEquals(tudo, noNorte + noSul, recurso)
        }
        assertEquals(setOf(areaSul.id!!), listar("/api/areascomuns", duplo, sul))
        listOf("condominios", "apartamentos", "areascomuns", "reservas", "encomendas", "ocorrencias", "usuarios").forEach {
            val alheio = listar("/api/$it", sindico, sul)
            assertTrue(alheio.isEmpty() || alheio == setOf(sindico.id), "$it: $alheio")
        }
        assertTrue(listar("/api/apartamentos", morador, sul).isEmpty())
        assertEquals(404, chamar("GET", "/api/areascomuns/${areaSul.id}", sindico, cabecalhos = emUso(sul)).status)

        assertEquals(201, status("POST", "/api/ocorrencias", duplo,
            """{"condominioId":${sul.id},"descricao":"Portão rangendo muito","categoria":"Manutenção","status":"Aberta"}"""))
        assertTrue(listar("/api/ocorrencias", duplo, norte).intersect(listar("/api/ocorrencias", duplo, sul)).isEmpty())
        assertTrue(listar("/api/condominios", antigoAdmin, sul).isEmpty())
    }

    @Test
    fun reservaRecusaPeriodoSobrepostoSomenteNaMesmaArea() {
        val inicio = daqui(40)
        assertEquals(201, status("POST", "/api/reservas", morador, reserva(areaNorte, morador, inicio)))
        val minha = listar("/api/reservas", morador).max()
        assertEquals(409, status("POST", "/api/reservas", sindico, reserva(areaNorte, sindico, inicio.plusHours(1))))
        assertEquals(201, status("POST", "/api/reservas", sindico, reserva(areaNorte, sindico, inicio.plusHours(2))))
        assertEquals(201, status("POST", "/api/reservas", duplo, reserva(areaSul, duplo, inicio)))
        assertEquals(200, status("PUT", "/api/reservas/$minha", morador, reserva(areaNorte, morador, inicio, 1)))
        assertEquals(409, status("PUT", "/api/reservas/$minha", morador, reserva(areaNorte, morador, inicio, 3)))
    }

    private fun menu(quem: Pessoa, parametros: String) = ler("/api/menu$parametros", quem).associate { item ->
        item.get("id").asText() to listOf("criar", "editar", "excluir").joinToString("") {
            if (item.get(it).asBoolean()) it.take(2) else "--"
        }
    }

    @Test
    fun menuOfereceOsCadastrosConformePapelEIndicaOsIcones() {
        val doSindico = menu(sindico, "?condominioId=${norte.id}")
        listOf("apartamentos", "areascomuns", "reservas", "visitantes", "visitas", "encomendas", "ocorrencias",
            "cobrancas", "pagamentos", "despesas", "usuarios", "condominios").forEach { assertTrue(it in doSindico, it) }
        assertEquals("credex", doSindico["despesas"])
        assertEquals("credex", doSindico["usuarios"])

        val doMorador = menu(morador, "?condominioId=${norte.id}")
        assertEquals("----" + "--", doMorador["cobrancas"])
        assertEquals("credex", doMorador["ocorrencias"])
        assertEquals("credex", doMorador["reservas"])
        assertEquals("------", doMorador["pagamentos"])
        listOf("despesas", "usuarios").forEach { assertFalse(it in doMorador, it) }

        val doPorteiro = menu(porteiro, "?condominioId=${norte.id}")
        assertEquals("cred--", doPorteiro["encomendas"])
        listOf("reservas", "cobrancas", "pagamentos", "despesas", "usuarios")
            .forEach { assertFalse(it in doPorteiro, it) }

        val doAntigoAdmin = menu(antigoAdmin, "")
        assertEquals(setOf("condominios", "vinculos"), doAntigoAdmin.keys)
        assertEquals("cr----", doAntigoAdmin["condominios"])
    }
}
