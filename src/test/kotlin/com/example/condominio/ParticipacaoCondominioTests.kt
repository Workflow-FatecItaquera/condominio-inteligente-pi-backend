package com.example.condominio

import com.example.condominio.model.*
import com.example.condominio.repository.SolicitacaoIngressoRepository
import com.example.condominio.repository.VinculoApartamentoRepository
import com.example.condominio.repository.VinculoCondominioRepository
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest

/** Cadastro, verificação, pesquisa, aprovação de ingresso e gestão de membros em dois condomínios. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:participacao;MODE=MySQL;DB_CLOSE_DELAY=-1"
])
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ParticipacaoCondominioTests : ApoioDeTeste() {

    @Autowired private lateinit var vinculos: VinculoCondominioRepository
    @Autowired private lateinit var ocupacoes: VinculoApartamentoRepository
    @Autowired private lateinit var solicitacoes: SolicitacaoIngressoRepository

    private lateinit var leste: Condominio
    private lateinit var oeste: Condominio
    private lateinit var l101: Apartamento
    private lateinit var o101: Apartamento
    private lateinit var admin: Pessoa
    private lateinit var sindicoLeste: Pessoa
    private lateinit var porteiroLeste: Pessoa
    private lateinit var moradorLeste: Pessoa
    private lateinit var sindicoOeste: Pessoa

    @BeforeAll
    fun preparar() {
        leste = condominio("Vila Leste", "12000000000101")
        oeste = condominio("Vila Oeste", "12000000000102")
        l101 = unidade(leste, 101)
        o101 = unidade(oeste, 101)
        admin = administrador()
        sindicoLeste = membro("sindico-l", leste, PapelCondominio.SINDICO)
        porteiroLeste = membro("porteiro-l", leste, PapelCondominio.PORTARIA)
        moradorLeste = membro("morador-l", leste, PapelCondominio.MORADOR, l101)
        sindicoOeste = membro("sindico-o", oeste, PapelCondominio.SINDICO)
    }

    private fun dadosDeCondominio(nome: String, cnpj: String, extra: String = "") =
        """{"nome":"$nome","cnpj":"$cnpj","rua":"Rua Nova","numero":"5","bairro":"Centro","cidade":"Santos","uf":"SP"$extra}"""

    private fun vinculoDe(quem: Pessoa, onde: Condominio) = vinculos.findByUsuarioIdAndCondominioId(quem.id, onde.id!!)!!

    private fun nomesNaBusca(termo: String, quem: Pessoa) =
        ler("/api/primeiro-acesso/condominios?q=$termo", quem).map { it.get("nome").asText() }

    @Test
    fun cadastroAutonomoFicaPendenteAteAVerificacao() {
        val fundador = pessoa("fundador")
        val id = criado("/api/portal/condominios", fundador,
            dadosDeCondominio("Solar Fundado", "12000000000201", ""","statusVerificacao":"VERIFICADO","criadoPor":"${admin.id}""""))
        val salvo = condominios.findById(id).orElseThrow()
        assertEquals(StatusVerificacao.PENDENTE, salvo.statusVerificacao)
        val eu = ler("/api/usuarios/me", fundador).get("condominios").single()
        assertEquals(listOf("SINDICO"), eu.get("papeis").map { it.asText() })
        assertEquals("PENDENTE", eu.get("statusVerificacao").asText())

        // Enquanto pendente: invisível na busca, sem pedidos e sem autoverificação.
        val candidato = pessoa("cedo")
        assertTrue(nomesNaBusca("Solar", candidato).isEmpty())
        assertEquals(404, status("GET", "/api/primeiro-acesso/condominios/$id/apartamentos", candidato))
        assertEquals(404, status("POST", "/api/vinculos", candidato, """{"condominioId":"$id","papel":"PORTARIA"}"""))
        assertEquals(403, status("POST", "/api/portal/condominios/$id/acoes/aprovar", fundador, "{}"))
        assertEquals(403, status("POST", "/admin/verificacoes/$id/aprovar", fundador))
        assertEquals(403, status("POST", "/api/portal/condominios/$id/acoes/aprovar", sindicoLeste, "{}"))

        assertEquals(409, status("POST", "/api/portal/condominios", candidato, dadosDeCondominio("Cópia", "12000000000201")))
        assertEquals(409, status("POST", "/api/portal/condominios", admin, dadosDeCondominio("Cópia", "12000000000101")))

        assertTrue(ler("/api/aprovacoes", admin).any { it.get("recurso").asText() == "condominios" && it.get("id").asLong() == id })
        assertTrue(ler("/admin/verificacoes", admin).any { it.get("id").asLong() == id })
        // O contador da tela inicial conta o mesmo que a lista, verificações incluídas.
        assertEquals(ler("/api/aprovacoes", admin).size(), ler("/api/indicadores", admin).get("Aprovações pendentes").asInt())
        assertEquals(204, status("POST", "/api/portal/condominios/$id/acoes/aprovar", admin, "{}"))
        assertEquals(409, status("POST", "/admin/verificacoes/$id/recusar", admin))

        assertEquals(listOf("Solar Fundado"), nomesNaBusca("Solar", candidato))
        val achado = ler("/api/condominios/busca?q=Solar", candidato).single()
        assertFalse(achado.has("cnpj"))
        assertFalse(achado.has("rua"))
        criado("/api/vinculos", candidato, """{"condominioId":"$id","papel":"PORTARIA"}""")
        // Verificado, o CNPJ não muda pelas mãos do síndico.
        assertEquals(403, status("PUT", "/api/portal/condominios/$id", fundador, dadosDeCondominio("Solar Fundado", "12000000000299")))
    }

    @Test
    fun limiteDeCondominiosAguardandoVerificacaoERecusa() {
        val insistente = pessoa("insistente")
        val ids = (1..3).map { criado("/api/portal/condominios", insistente, dadosDeCondominio("Fila $it", "1200000000030$it")) }
        assertEquals(409, status("POST", "/api/portal/condominios", insistente, dadosDeCondominio("Fila 4", "12000000000304")))
        assertEquals(204, status("POST", "/admin/verificacoes/${ids[0]}/recusar", admin))
        assertEquals(StatusVerificacao.REJEITADO, condominios.findById(ids[0]).orElseThrow().statusVerificacao)
        assertTrue(nomesNaBusca("Fila", insistente).isEmpty())
        criado("/api/portal/condominios", insistente, dadosDeCondominio("Fila 4", "12000000000304"))
    }

    @Test
    fun sindicoAprovaMoradorSomenteNoProprioCondominio() {
        val candidato = pessoa("quer-morar")
        assertEquals(listOf("Vila Leste"), nomesNaBusca("Leste", candidato))
        val unidades = ler("/api/primeiro-acesso/condominios/${leste.id}/apartamentos", candidato)
        assertEquals("Bloco A · 101", unidades.single { it.get("id").asLong() == l101.id }.get("nome").asText())
        assertTrue(unidades.none { it.get("id").asLong() == o101.id })
        val pedido = criado("/api/vinculos", candidato, """{"apartamentoId":"${l101.id}"}""")

        for (intruso in listOf(sindicoOeste, moradorLeste, porteiroLeste)) {
            assertEquals(404, status("POST", "/api/vinculos/$pedido/acoes/aprovar", intruso, "{}"))
            assertEquals(404, status("POST", "/api/vinculos/$pedido/acoes/recusar", intruso, "{}"))
        }
        assertEquals(403, status("POST", "/api/vinculos/$pedido/acoes/aprovar", candidato, "{}"))
        assertTrue(ler("/api/aprovacoes", sindicoOeste).none { it.get("id").asLong() == pedido })
        assertEquals(0, ler("/api/aprovacoes?condominioId=${leste.id}", sindicoOeste).size())
        assertEquals(0, ler("/api/aprovacoes", moradorLeste).size())
        assertNull(vinculos.findByUsuarioIdAndCondominioId(candidato.id, leste.id!!))

        val pendencia = ler("/api/aprovacoes?condominioId=${leste.id}", sindicoLeste).single { it.get("id").asLong() == pedido }
        assertEquals("vinculos", pendencia.get("recurso").asText())
        assertEquals(204, status("POST", "/api/vinculos/$pedido/acoes/aprovar", sindicoLeste, """{"tipo":"LOCATARIO"}"""))
        assertEquals(409, status("POST", "/api/vinculos/$pedido/acoes/aprovar", sindicoLeste, "{}"))
        assertEquals(409, status("POST", "/api/vinculos/$pedido/acoes/recusar", sindicoLeste, "{}"))

        val vinculo = vinculoDe(candidato, leste)
        val ocupacao = ocupacoes.findAllByVinculoIdAndFimEmIsNull(vinculo.id!!).single()
        assertEquals(TipoOcupacao.LOCATARIO, ocupacao.tipo)
        // A unidade já tinha responsável financeiro.
        assertFalse(ocupacao.responsavelFinanceiro)
        val decidido = solicitacoes.findById(pedido).orElseThrow()
        assertEquals(StatusSolicitacao.APROVADA, decidido.status)
        assertEquals(vinculoDe(sindicoLeste, leste).id, decidido.decididaPor?.id)
        assertEquals("Aprovado", ler("/api/vinculos/$pedido", candidato).get("status").asText())
        // Passa a ver as unidades do próprio condomínio, e nenhuma do outro.
        val visiveis = ids("/api/portal/apartamentos?pagina=0&tamanho=100", candidato)
        assertTrue(l101.id in visiveis)
        assertFalse(o101.id in visiveis)
        assertEquals(404, status("GET", "/api/portal/apartamentos/${o101.id}", candidato))
        assertEquals(409, status("POST", "/api/vinculos", candidato, """{"apartamentoId":"${l101.id}"}"""))
    }

    @Test
    fun porteiroAprovadoOperaApenasNoCondominioEPedidoRecusadoNaoConcedeNada() {
        val porteiro = pessoa("quer-portaria")
        val aceito = criado("/api/vinculos", porteiro, """{"condominioId":"${oeste.id}","papel":"PORTARIA"}""")
        val negado = criado("/api/vinculos", porteiro, """{"condominioId":"${leste.id}","papel":"PORTARIA"}""")
        assertEquals(204, status("POST", "/api/vinculos/$aceito/acoes/aprovar", sindicoOeste, "{}"))
        assertEquals(204, status("POST", "/api/vinculos/$negado/acoes/recusar", sindicoLeste, """{"resposta":"Quadro completo"}"""))

        assertEquals("Quadro completo", ler("/api/vinculos/$negado", porteiro).get("motivo").asText())
        assertNull(vinculos.findByUsuarioIdAndCondominioId(porteiro.id, leste.id!!))
        val eu = ler("/api/usuarios/me", porteiro).get("condominios").single()
        assertEquals(oeste.id, eu.get("id").asLong())
        assertEquals(listOf("PORTARIA"), eu.get("papeis").map { it.asText() })

        criado("/api/portal/encomendas", porteiro, """{"apartamentoId":"${o101.id}","descricao":"Caixa","codigo":"ENC-1"}""")
        assertEquals(403, status("POST", "/api/portal/encomendas", porteiro, """{"apartamentoId":"${l101.id}","descricao":"Caixa","codigo":"ENC-1"}"""))
        // Portaria não decide pedidos nem gerencia unidades.
        assertEquals(0, ler("/api/aprovacoes", porteiro).size())
        assertEquals(403, status("POST", "/api/portal/ocupacoes", porteiro,
            """{"vinculoId":"${vinculoDe(porteiro, oeste).id}","apartamentoId":"${o101.id}","tipo":"LOCATARIO"}"""))
        // Pode tentar de novo depois da recusa.
        criado("/api/vinculos", porteiro, """{"condominioId":"${leste.id}","papel":"PORTARIA"}""")
    }

    @Test
    fun membrosEOcupacoesFicamIsoladosEPreservamOSindico() {
        val l201 = unidade(leste, 201)
        val pessoa = membro("equipe", leste, PapelCondominio.PORTARIA)
        val vinculo = vinculoDe(pessoa, leste).id!!
        val doSindico = vinculoDe(sindicoLeste, leste).id!!

        assertTrue(vinculo in ids("/api/portal/membros?pagina=0&tamanho=100", sindicoLeste))
        assertFalse(vinculo in ids("/api/portal/membros?pagina=0&tamanho=100", sindicoOeste))
        assertTrue(ids("/api/portal/membros?pagina=0", moradorLeste).isEmpty())
        assertTrue(ler("/api/portal/membros/$vinculo", porteiroLeste).get("email").isNull)
        assertEquals(404, status("GET", "/api/portal/membros/$vinculo", sindicoOeste))
        assertEquals(404, status("POST", "/api/portal/membros/$vinculo/acoes/suspender", sindicoOeste, "{}"))
        assertEquals(403, status("POST", "/api/portal/membros/$vinculo/acoes/suspender", porteiroLeste, "{}"))
        assertEquals(403, status("POST", "/api/portal/membros/$doSindico/acoes/encerrar", sindicoLeste, "{}"))
        assertEquals(409, status("POST", "/api/portal/membros/$doSindico/acoes/encerrar", admin, "{}"))

        // Associação exige membro e unidade do mesmo condomínio.
        fun corpo(apartamento: Apartamento) =
            """{"vinculoId":"$vinculo","apartamentoId":"${apartamento.id}","tipo":"PROPRIETARIO","responsavelFinanceiro":"true"}"""
        assertEquals(404, status("POST", "/api/portal/ocupacoes", sindicoOeste, corpo(o101)))
        assertEquals(400, status("POST", "/api/portal/ocupacoes", sindicoLeste, corpo(o101)))
        // A falha não deixa o papel de morador para trás.
        assertEquals(1, ler("/api/usuarios/me", pessoa).get("condominios").single().get("papeis").size())
        val ocupacao = criado("/api/portal/ocupacoes", sindicoLeste, corpo(l201))
        assertEquals(409, status("POST", "/api/portal/ocupacoes", sindicoLeste, corpo(l201)))
        assertEquals(409, status("DELETE", "/api/portal/apartamentos/${l201.id}", sindicoLeste))
        assertEquals(setOf(l201.id!!), ids("/api/portal/apartamentos?pagina=0", pessoa).intersect(setOf(l201.id!!)))

        assertEquals(404, status("POST", "/api/portal/ocupacoes/$ocupacao/acoes/encerrar", sindicoOeste, "{}"))
        assertEquals(204, status("POST", "/api/portal/ocupacoes/$ocupacao/acoes/encerrar", sindicoLeste, "{}"))
        assertEquals(listOf("PORTARIA"), ler("/api/usuarios/me", pessoa).get("condominios").single().get("papeis").map { it.asText() })

        assertEquals(204, status("POST", "/api/portal/membros/$vinculo/acoes/suspender", sindicoLeste, "{}"))
        assertEquals(0, ler("/api/usuarios/me", pessoa).get("condominios").size())
        assertEquals(204, status("POST", "/api/portal/membros/$vinculo/acoes/reativar", sindicoLeste, "{}"))
        assertEquals(204, status("POST", "/api/portal/membros/$vinculo/acoes/encerrar", sindicoLeste, "{}"))
        assertEquals(StatusVinculo.ENCERRADO, vinculos.findById(vinculo).orElseThrow().status)
    }
}
