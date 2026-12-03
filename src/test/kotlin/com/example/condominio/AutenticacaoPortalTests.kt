package com.example.condominio

import com.example.condominio.model.*
import com.example.condominio.repository.VinculoCondominioRepository
import com.example.condominio.security.AdminInicial
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

/** Conta autenticada, menu, pedidos de ingresso e recursos do portal, sempre com dois condomínios. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:portal;MODE=MySQL;DB_CLOSE_DELAY=-1"
])
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class AutenticacaoPortalTests : ApoioDeTeste() {

    @Autowired private lateinit var vinculos: VinculoCondominioRepository

    private lateinit var norte: Condominio
    private lateinit var sul: Condominio
    private lateinit var n101: Apartamento
    private lateinit var n102: Apartamento
    private lateinit var s101: Apartamento
    private lateinit var sindicoNorte: Pessoa
    private lateinit var porteiroNorte: Pessoa
    private lateinit var moradorNorte: Pessoa
    private lateinit var sindicoSul: Pessoa
    private lateinit var duplo: Pessoa

    @BeforeAll
    fun preparar() {
        norte = condominio("Portal Norte", "11000000000101")
        sul = condominio("Portal Sul", "11000000000102")
        n101 = unidade(norte, 101)
        n102 = unidade(norte, 102)
        s101 = unidade(sul, 101)
        sindicoNorte = membro("sindico-n", norte, PapelCondominio.SINDICO)
        porteiroNorte = membro("porteiro-n", norte, PapelCondominio.PORTARIA)
        moradorNorte = membro("morador-n", norte, PapelCondominio.MORADOR, n101)
        sindicoSul = membro("sindico-s", sul, PapelCondominio.SINDICO)
        duplo = membro("duplo", norte, PapelCondominio.SINDICO)
        val noSul = vinculoService.vincular(duplo.id, sul.id!!, setOf(PapelCondominio.MORADOR))
        vinculoService.associarApartamento(noSul.id!!, s101.id!!, TipoOcupacao.LOCATARIO)
    }

    private fun menu(quem: Pessoa, parametros: String = "") =
        ler("/api/menu$parametros", quem).associate { it.get("id").asText() to it.get("criar").asBoolean() }

    @Test
    fun administradorInicialExigeSenhaDefinidaPeloAmbiente() {
        for (fraca in listOf("", "   ", "curta")) {
            AdminInicial(usuarioService, "Sem Senha", "82000000001", "999999999", "sem-senha@example.test", fraca).run()
        }
        assertNull(usuarios.findByEmail("sem-senha@example.test"))
    }

    @Test
    fun cadastroPublicoCriaContaSemVinculoENaoAceitaPapeis() {
        val corpo = """{"nome":"Conta Nova","cpf":"81000000001","email":"nova@example.test","senha":"$senha",
            "papeis":"ADMIN","papelGlobal":"ADMIN","active":true}"""
        assertEquals(201, chamar("POST", "/auth/register", corpo = corpo).status)
        val nova = Pessoa(usuarios.findByEmail("nova@example.test")!!.id!!, "nova@example.test", entrar("nova@example.test").corpo)

        val eu = ler("/api/usuarios/me", nova)
        assertEquals("USUARIO", eu.get("papelGlobal").asText())
        assertEquals("true", eu.get("avisosAtivos").asText())
        assertEquals(0, eu.get("condominios").size())
        assertEquals(0, eu.get("vinculos").size())
        assertTrue(eu.get("condominioId").isNull)
        assertFalse(eu.has("senha"))
        assertFalse(eu.has("cpf"))

        assertEquals(setOf("condominios", "vinculos"), menu(nova).keys)
        assertEquals(emptySet<Long>(), ids("/api/portal/apartamentos?pagina=0", nova))
        assertEquals(emptySet<Long>(), ids("/api/portal/condominios?pagina=0", nova))
        // Informar um condomínio no menu não abre nada para quem não é membro.
        assertEquals(setOf("condominios", "vinculos"), menu(nova, "?condominioId=${norte.id}&perfil=SINDICO").keys)
        assertEquals(403, status("GET", "/admin/verificacoes", nova))
        assertEquals(401, chamar("GET", "/api/usuarios/me").status)
    }

    @Test
    fun perfilPermiteSomenteDadosPessoaisETrocaDeSenha() {
        val pessoa = pessoa("perfil")
        assertEquals(200, status("PUT", "/api/usuarios/me", pessoa,
            """{"nome":"Nome Alterado","telefone":"","foto":"","avisosAtivos":"false","papelGlobal":"ADMIN","papeis":"ADMIN","active":"false","email":"outro@example.test"}"""))
        val salvo = usuarios.findById(pessoa.id).orElseThrow()
        assertEquals("Nome Alterado", salvo.nome)
        assertEquals(pessoa.email, salvo.email)
        assertEquals(PapelGlobal.USUARIO, salvo.papelGlobal)
        assertFalse(salvo.ehAdminPlataforma())
        assertTrue(salvo.active)
        assertFalse(salvo.avisosAtivos)
        assertEquals(403, status("PUT", "/api/usuarios/${pessoa.id}/papeis", pessoa, """{"papel":"ADMIN"}"""))

        assertEquals(400, status("PUT", "/api/usuarios/me/senha", pessoa, """{"atual":"errada","nova":"nova-senha-123"}"""))
        assertEquals(400, status("PUT", "/api/usuarios/me/senha", pessoa, """{"atual":"$senha","nova":"curta"}"""))
        assertEquals(204, status("PUT", "/api/usuarios/me/senha", pessoa, """{"atual":"$senha","nova":"nova-senha-123"}"""))
        assertEquals(401, entrar(pessoa.email).status)
        assertEquals(200, entrar(pessoa.email, "nova-senha-123").status)
    }

    @Test
    fun contaListaCadaCondominioComOsPapeisDele() {
        val eu = ler("/api/usuarios/me", duplo)
        val papeis = eu.get("condominios").associate { c -> c.get("id").asLong() to c.get("papeis").map { it.asText() } }
        assertEquals(mapOf(norte.id!! to listOf("SINDICO"), sul.id!! to listOf("MORADOR")), papeis)
        val noSul = eu.get("vinculos").single { it.get("condominioId").asLong() == sul.id }
        assertEquals(s101.id, noSul.get("apartamentoId").asLong())
        assertEquals("Aprovado", noSul.get("status").asText())

        // Síndico no Norte, apenas morador no Sul.
        assertEquals(true, menu(duplo, "?condominioId=${norte.id}")["areascomuns"])
        assertEquals(false, menu(duplo, "?condominioId=${sul.id}")["areascomuns"])
        assertEquals(false, menu(duplo, "?condominioId=${sul.id}&perfil=SINDICO")["areascomuns"])
        assertEquals(false, menu(duplo, "?condominioId=${norte.id}&perfil=ADMIN")["encomendas"])
        assertEquals(201, status("POST", "/api/portal/areascomuns", duplo,
            """{"condominioId":"${norte.id}","nome":"Churrasqueira","tipo":"Lazer","capacidade":"20"}"""))
        assertEquals(403, status("POST", "/api/portal/areascomuns", duplo,
            """{"condominioId":"${sul.id}","nome":"Churrasqueira","tipo":"Lazer","capacidade":"20"}"""))
    }

    @Test
    fun pedidoDeIngressoNaoConcedeAcessoNemElevaPrivilegio() {
        val candidato = pessoa("candidato")
        assertEquals(403, status("POST", "/api/vinculos", candidato, """{"condominioId":"${norte.id}","papel":"SINDICO"}"""))
        assertEquals(400, status("POST", "/api/vinculos", candidato, """{"condominioId":"${norte.id}","papel":"ADMIN"}"""))
        assertEquals(400, status("POST", "/api/vinculos", candidato, """{"condominioId":"${sul.id}","apartamentoId":"${n102.id}"}"""))
        val pedido = criado("/api/vinculos", candidato, """{"apartamentoId":"${n102.id}","usuarioId":"${moradorNorte.id}","status":"APROVADA"}""")
        assertEquals(409, status("POST", "/api/vinculos", candidato, """{"apartamentoId":"${n102.id}"}"""))

        val detalhe = ler("/api/vinculos/$pedido", candidato)
        assertEquals("Aguardando", detalhe.get("status").asText())
        assertEquals(candidato.email, detalhe.get("email").asText())
        assertTrue(detalhe.get("podeExcluir").asBoolean())
        assertEquals("Aguardando", ler("/api/usuarios/me", candidato).get("vinculos").single().get("status").asText())
        assertEquals(emptySet<Long>(), ids("/api/portal/apartamentos?pagina=0", candidato))
        assertNull(vinculos.findByUsuarioIdAndCondominioId(candidato.id, norte.id!!))

        assertEquals(setOf(pedido), ids("/api/vinculos?pagina=0", candidato))
        assertTrue(pedido in ids("/api/vinculos?pagina=0&condominioId=${norte.id}", sindicoNorte))
        assertEquals(404, status("GET", "/api/vinculos/$pedido", sindicoSul))
        assertEquals(404, status("GET", "/api/vinculos/$pedido", moradorNorte))
        assertEquals(404, status("DELETE", "/api/vinculos/$pedido", sindicoSul))
        assertEquals(403, status("DELETE", "/api/vinculos/$pedido", sindicoNorte))
        assertEquals(204, status("DELETE", "/api/vinculos/$pedido", candidato))
        assertEquals("Encerrado", ler("/api/vinculos/$pedido", candidato).get("status").asText())
        criado("/api/vinculos", candidato, """{"apartamentoId":"${n102.id}"}""")
    }

    @Test
    fun condominioNaoVerificadoEMembroSuspensoNaoRecebemPedidos() {
        val pendente = condominio("Portal Pendente", "11000000000103", StatusVerificacao.PENDENTE)
        val p101 = unidade(pendente, 101)
        val pessoa = pessoa("sem-acesso")
        assertEquals(404, status("POST", "/api/vinculos", pessoa, """{"apartamentoId":"${p101.id}"}"""))
        assertEquals(404, status("POST", "/api/vinculos", pessoa, """{"condominioId":"${pendente.id}","papel":"PORTARIA"}"""))
        val suspenso = membro("suspenso", norte, PapelCondominio.MORADOR)
        vinculoService.suspender(vinculos.findByUsuarioIdAndCondominioId(suspenso.id, norte.id!!)!!.id!!)
        assertEquals(403, status("POST", "/api/vinculos", suspenso, """{"apartamentoId":"${n102.id}"}"""))
        assertEquals(403, status("POST", "/api/vinculos", suspenso, """{"condominioId":"${norte.id}","papel":"PORTARIA"}"""))
    }

    @Test
    fun recursosDoPortalRespeitamOCondominio() {
        assertEquals(setOf(n101.id!!, n102.id!!), ids("/api/portal/apartamentos?pagina=0", sindicoNorte))
        assertEquals(setOf(s101.id!!), ids("/api/portal/apartamentos?pagina=0", sindicoSul))
        assertEquals(404, status("GET", "/api/portal/apartamentos/${s101.id}", sindicoNorte))
        assertEquals(403, status("POST", "/api/portal/apartamentos", sindicoNorte,
            """{"condominioId":"${sul.id}","bloco":"B","numero":"201","andar":"2","interfone":""}"""))
        assertEquals(403, status("POST", "/api/portal/apartamentos", moradorNorte,
            """{"condominioId":"${norte.id}","bloco":"B","numero":"201","andar":"2","interfone":""}"""))
        assertEquals(409, status("POST", "/api/portal/apartamentos", sindicoNorte,
            """{"condominioId":"${norte.id}","bloco":"A","numero":"101","andar":"1","interfone":""}"""))
        val invalido = chamar("POST", "/api/portal/apartamentos", sindicoNorte,
            """{"condominioId":"${norte.id}","bloco":"BLOCO-LONGO-DEMAIS","numero":"1","andar":"1"}""")
        assertEquals(400, invalido.status)
        assertTrue(invalido.json.has("bloco"))

        val encomenda = criado("/api/portal/encomendas", porteiroNorte,
            """{"apartamentoId":"${n101.id}","codigo":"PKG-1","descricao":"Caixa média","recebidaEm":""}""")
        assertEquals(setOf(encomenda), ids("/api/portal/encomendas?pagina=0", moradorNorte))
        assertEquals(emptySet<Long>(), ids("/api/portal/encomendas?pagina=0", sindicoSul))
        assertEquals(403, status("POST", "/api/portal/encomendas/$encomenda/acoes/retirar", moradorNorte, "{}"))
        assertEquals(404, status("POST", "/api/portal/encomendas/$encomenda/acoes/retirar", sindicoSul, "{}"))
        assertEquals(204, status("POST", "/api/portal/encomendas/$encomenda/acoes/retirar", porteiroNorte, "{}"))
        assertEquals(409, status("POST", "/api/portal/encomendas/$encomenda/acoes/retirar", porteiroNorte, "{}"))

        val ocorrencia = criado("/api/portal/ocorrencias", moradorNorte,
            """{"condominioId":"${norte.id}","categoria":"Barulho","descricao":"Barulho depois das 22 horas"}""")
        assertEquals(403, status("POST", "/api/portal/ocorrencias/$ocorrencia/acoes/atender", moradorNorte, """{"resposta":""}"""))
        assertEquals(400, status("POST", "/api/portal/ocorrencias/$ocorrencia/acoes/resolver", sindicoNorte, """{"resposta":""}"""))
        assertEquals(204, status("POST", "/api/portal/ocorrencias/$ocorrencia/acoes/resolver", sindicoNorte, """{"resposta":"Morador orientado"}"""))
        assertEquals("Morador orientado", ler("/api/portal/ocorrencias/$ocorrencia", moradorNorte).get("resposta").asText())
        assertEquals(404, status("GET", "/api/portal/ocorrencias/$ocorrencia", sindicoSul))

        assertEquals(setOf(norte.id!!), ids("/api/portal/condominios?pagina=0&condominioId=${norte.id}", sindicoNorte))
        val indicadores = ler("/api/indicadores?condominioId=${sul.id}", sindicoNorte)
        assertEquals(0, indicadores.get("Unidades").asInt())
        assertEquals(0, ler("/api/notificacoes", sindicoNorte).size())
    }

    @Test
    fun rotaAntigaDeVisitantesEPortaoSeguemBloqueados() {
        listOf(sindicoNorte, porteiroNorte, moradorNorte).forEach { quem ->
            assertEquals(403, status("GET", "/api/visitantes", quem))
            assertEquals(403, status("POST", "/api/visitantes", quem, """{"nome":"Visita","documento":"123456"}"""))
            assertEquals(403, status("POST", "/api/dispositivos/qualquer/abrir", quem))
        }
        val admin = administrador()
        assertEquals(403, status("POST", "/api/visitantes", admin, """{"nome":"Visita","documento":"123456"}"""))
        assertEquals(403, status("POST", "/api/dispositivos/qualquer/abrir", admin))
        // Visitantes e visitas aparecem para quem tem vínculo no condomínio em uso, nunca para o administrador.
        listOf(sindicoNorte, porteiroNorte, moradorNorte).forEach { quem ->
            val modulos = menu(quem, "?condominioId=${norte.id}")
            assertEquals(true, modulos["visitantes"])
            assertEquals(true, modulos["visitas"])
        }
        assertFalse("visitantes" in menu(porteiroNorte, "?condominioId=${sul.id}"))
        assertFalse("visitas" in menu(admin, "?condominioId=${norte.id}"))
        assertFalse("visitantes" in menu(admin, "?condominioId=${norte.id}&perfil=SINDICO"))
    }

    @Test
    fun navegadorPodeEnviarOCabecalhoDePerfil() {
        val preflight = HttpClient.newHttpClient().send(
            HttpRequest.newBuilder(URI.create("http://localhost:$porta/api/usuarios/me"))
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .header("Origin", "http://localhost:8081")
                .header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "authorization,x-perfil")
                .build(),
            HttpResponse.BodyHandlers.ofString()
        )
        assertEquals(200, preflight.statusCode())
    }
}
