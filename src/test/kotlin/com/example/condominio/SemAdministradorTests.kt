package com.example.condominio

import com.example.condominio.model.Condominio
import com.example.condominio.model.PapelCondominio.MORADOR
import com.example.condominio.model.PapelCondominio.PORTARIA
import com.example.condominio.model.PapelCondominio.SINDICO
import com.example.condominio.model.PapelGlobal
import com.example.condominio.model.StatusVerificacao
import com.example.condominio.service.LogMovimentoService
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicInteger

/** Só existem morador, porteiro e síndico. Cada um age apenas no próprio condomínio. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:sem-administrador;MODE=MySQL;DB_CLOSE_DELAY=-1"
])
class SemAdministradorTests : ApoioDeTeste() {

    @Autowired private lateinit var listener: LogMovimentoService

    private class Cenario(val condominio: Condominio, val sindico: Pessoa, val porteiro: Pessoa, val morador: Pessoa) {
        val id get() = condominio.id!!
        val dispositivos get() = "/api/condominios/$id/dispositivos"
    }

    private companion object { val cnpjs = AtomicInteger(5000) }

    private fun cenario(nome: String): Cenario {
        val condominio = condominio("Condomínio $nome", "5500000000${cnpjs.incrementAndGet()}")
        val unidade = unidade(condominio, 101)
        return Cenario(
            condominio, membro("sindico-$nome", condominio, SINDICO), membro("porteiro-$nome", condominio, PORTARIA),
            membro("morador-$nome", condominio, MORADOR, unidade)
        )
    }

    private fun publicar(deviceId: String) = listener.processarMensagem(
        "condominio/$deviceId/eventos",
        ("""{"deviceId":"$deviceId","eventType":"MOTION_DETECTED","sensor":"PIR","macAddress":"AA:BB:CC:DD:EE:FF",""" +
            """"ipAddress":"192.168.0.10","timestamp":"HORARIO_INDISPONIVEL","cameraTriggered":true}""").toByteArray(),
        false
    )

    private fun mensagem(resposta: Resposta) = resposta.json.get("mensagem")?.asText() ?: resposta.corpo

    @Test
    fun contaDoAntigoAdministradorNaoTemMaisPrivilegios() {
        val c = cenario("legado")
        val antigo = pessoa("antigo")
        usuarios.save(usuarios.findById(antigo.id).orElseThrow().copy(papelGlobal = PapelGlobal.ADMIN, papeis = "ADMIN"))

        assertEquals(200, entrar(antigo.email).status)
        assertEquals(emptySet<Long>(), ids("/api/condominios", antigo))
        assertEquals(403, status("GET", c.dispositivos, antigo))
        assertEquals(403, status("GET", "/api/dispositivos/logs-movimento", antigo))
        assertEquals(403, status("GET", "/api/usuarios", antigo))
        assertEquals(403, status("DELETE", "/api/condominios/${c.id}", antigo))
        for (rota in listOf("/admin/verificacoes", "/admin/dispositivos", "/api/notificacoes")) {
            assertEquals(404, status("GET", rota, antigo), rota)
        }
        val menu = ler("/api/menu", antigo).map { it.get("id").asText() }
        assertEquals(setOf("condominios", "vinculos"), menu.toSet())
    }

    @Test
    fun quemCriaOCondominioViraSindicoEJaPodeUsarSemVerificacao() {
        val fundador = pessoa("fundador")
        fun dados(nome: String, final: Int) =
            """{"nome":"$nome","rua":"Rua Um","numero":"10","bairro":"Centro","cidade":"São Paulo","cnpj":"5600000000010$final"}"""
        val id = criado("/api/portal/condominios", fundador, dados("Solar Imediato", 1))
        (2..5).forEach { criado("/api/portal/condominios", fundador, dados("Outro $it", it)) }

        val meu = ler("/api/usuarios/me", fundador).get("condominios").first { it.get("id").asLong() == id }
        assertEquals(listOf("SINDICO"), meu.get("papeis").map { it.asText() })

        val candidato = pessoa("candidato")
        assertTrue(id in ids("/api/condominios/busca?q=Solar Imediato".replace(" ", "%20"), candidato))
        criado("/api/portal/apartamentos", fundador, """{"condominioId":"$id","bloco":"A","numero":"12","andar":"1"}""")
        val unidade = ler("/api/primeiro-acesso/condominios/$id/apartamentos", candidato).single().get("id").asLong()
        val pedido = criado("/api/vinculos", candidato, """{"apartamentoId":"$unidade"}""")
        val aprovacoes = ler("/api/aprovacoes", fundador)
        assertTrue(aprovacoes.any { it.get("id").asLong() == pedido })
        assertTrue(aprovacoes.all { it.get("recurso").asText() == "vinculos" })
        assertEquals(204, status("POST", "/api/portal/vinculos/$pedido/acoes/aprovar", fundador, "{}"))
        val acesso = ler("/api/usuarios/me", candidato).get("condominios").single()
        assertEquals(listOf("MORADOR"), acesso.get("papeis").map { it.asText() })
    }

    @Test
    fun condominioAntigoAguardandoVerificacaoFuncionaNormalmente() {
        val antigo = condominio("Antigo Sem Verificacao", "57000000000101", StatusVerificacao.PENDENTE)
        val sindico = membro("sindico-antigo", antigo, SINDICO)
        val candidato = pessoa("porteiro-novo")
        assertTrue(antigo.id in ids("/api/condominios/busca?q=Antigo", candidato))
        val pedido = criado("/api/vinculos", candidato, """{"condominioId":"${antigo.id}","papel":"PORTARIA"}""")
        assertEquals(204, status("POST", "/api/portal/vinculos/$pedido/acoes/aprovar", sindico, "{}"))
        assertEquals(200, status("GET", "/api/condominios/${antigo.id}/dispositivos", candidato))
        val registro = ler("/api/portal/condominios", sindico).get("content").single()
        assertEquals("Ativo", registro.get("status").asText())
        assertEquals(0, registro.get("acoes").size())
    }

    @Test
    fun sindicoAssociaEquipamentoPeloIdentificadorSemAdministrador() {
        val a = cenario("equip-a")
        val b = cenario("equip-b")
        val pedido = """{"identificadorExterno":"esp-demo-a","nome":"Portaria principal","localizacao":"Entrada"}"""
        assertEquals(403, status("POST", a.dispositivos, a.porteiro, pedido))
        assertEquals(403, status("POST", a.dispositivos, a.morador, pedido))
        assertEquals(403, status("POST", a.dispositivos, b.sindico, pedido))
        assertEquals(400, status("POST", a.dispositivos, a.sindico, """{"identificadorExterno":"a/b"}"""))

        val criado = chamar("POST", a.dispositivos, a.sindico, pedido)
        assertEquals(201, criado.status, criado.corpo)
        assertEquals("ATIVADO", criado.json.get("statusAtivacao").asText())
        assertEquals(a.id, criado.json.get("condominioId").asLong())
        val idA = criado.json.get("id").asLong()

        val repetido = chamar("POST", a.dispositivos, a.sindico, pedido)
        assertEquals(409, repetido.status)
        assertEquals("Este equipamento já está associado a este condomínio.", mensagem(repetido))
        val alheio = chamar("POST", b.dispositivos, b.sindico, pedido)
        assertEquals(409, alheio.status)
        assertEquals("Este equipamento já está vinculado a outro condomínio.", mensagem(alheio))

        assertEquals(setOf(idA), ids(a.dispositivos, a.porteiro))
        assertEquals(emptySet<Long>(), ids(b.dispositivos, b.porteiro))
        assertEquals(403, status("GET", a.dispositivos, b.porteiro))
        assertEquals(404, status("GET", "${b.dispositivos}/$idA", b.porteiro))

        // Equipamento que já publicou antes de ser associado: o passado continua sem condomínio.
        assertNull(publicar("esp-demo-vista")!!.condominio)
        val aproveitado = chamar("POST", b.dispositivos, b.sindico, """{"identificadorExterno":"esp-demo-vista"}""")
        assertEquals(201, aproveitado.status, aproveitado.corpo)
        val idB = aproveitado.json.get("id").asLong()
        assertNotNull(aproveitado.json.get("ultimoContatoEm").textValue())
        assertEquals(0, ler("${b.dispositivos}/$idB/eventos", b.porteiro).get("total").asInt())
        assertEquals(b.id, publicar("esp-demo-vista")!!.condominio!!.id)
        assertEquals(200, status("GET", "${b.dispositivos}/$idB/ultimo-movimento", b.porteiro))

        // Desvincular devolve o equipamento; o histórico fica com o condomínio que o recebeu.
        assertEquals(403, status("DELETE", "${b.dispositivos}/$idB", b.porteiro))
        assertEquals(403, status("DELETE", "${b.dispositivos}/$idB", a.sindico))
        assertEquals(404, status("DELETE", "${a.dispositivos}/$idB", a.sindico))
        assertEquals(204, status("DELETE", "${b.dispositivos}/$idB", b.sindico))
        assertEquals(emptySet<Long>(), ids(b.dispositivos, b.porteiro))
        assertEquals(1, ler("/api/condominios/${b.id}/eventos-dispositivos", b.porteiro).get("total").asInt())
        val migrado = chamar("POST", a.dispositivos, a.sindico, """{"identificadorExterno":"esp-demo-vista"}""")
        assertEquals(201, migrado.status, migrado.corpo)
        assertEquals(0, ler("${a.dispositivos}/$idB/eventos", a.porteiro).get("total").asInt())

        // Desativado continua no condomínio e volta com a mesma associação.
        assertEquals(200, status("POST", "${a.dispositivos}/$idA/desativar", a.sindico))
        assertEquals(409, status("POST", b.dispositivos, b.sindico, pedido))
        assertEquals(201, status("POST", a.dispositivos, a.sindico, pedido))
    }

    @Test
    fun situacaoDaIntegracaoVisivelSomenteParaPortariaESindicoDoCondominio() {
        val a = cenario("integra-a")
        val b = cenario("integra-b")
        val rota = "${a.dispositivos}/integracao"
        val situacao = ler(rota, a.porteiro)
        assertFalse(situacao.get("recebimento").get("habilitado").asBoolean())
        assertFalse(situacao.get("envio").get("disponivel").asBoolean())
        assertEquals(200, status("GET", rota, a.sindico))
        assertEquals(403, status("GET", rota, a.morador))
        assertEquals(403, status("GET", rota, b.porteiro))
    }

    @Test
    fun rotasAntigasDeEventosMostramSomenteOCondominioDeQuemConsulta() {
        val a = cenario("log-a")
        val b = cenario("log-b")
        assertEquals(201, status("POST", a.dispositivos, a.sindico, """{"identificadorExterno":"esp-log-a"}"""))
        assertEquals(201, status("POST", b.dispositivos, b.sindico, """{"identificadorExterno":"esp-log-b"}"""))
        publicar("esp-log-a")
        publicar("esp-log-b")
        publicar("esp-log-desconhecido")

        fun vistos(quem: Pessoa) = ler("/api/dispositivos/logs-movimento", quem).map { it.get("deviceId").asText() }.toSet()
        assertEquals(setOf("esp-log-a"), vistos(a.porteiro))
        assertEquals(setOf("esp-log-b"), vistos(b.sindico))
        assertEquals(403, status("GET", "/api/dispositivos/logs-movimento", a.morador))
        assertEquals(200, status("GET", "/api/dispositivos/esp-log-a", a.porteiro))
        assertEquals(404, status("GET", "/api/dispositivos/esp-log-a", b.porteiro))
        assertEquals(403, status("POST", "/api/dispositivos/esp-log-a/abrir", a.porteiro))
    }

    @Test
    fun financeiroSomenteDoSindicoEMoradorVeApenasAsProprias() {
        val a = cenario("fin-a")
        val minha = ler("/api/apartamentos", a.morador).single().get("id").asLong()
        val outra = unidade(a.condominio, 202).id!!
        assertEquals(setOf(minha, outra), ids("/api/apartamentos", a.sindico))
        val hoje = LocalDate.now()
        fun cobrar(unidade: Long): Long {
            val antes = ids("/api/cobrancas", a.sindico)
            assertEquals(201, status("POST", "/api/cobrancas", a.sindico,
                """{"apartamentoId":$unidade,"competencia":"2026-12","descricao":"Taxa","valor":100,"vencimento":"$hoje"}"""))
            return (ids("/api/cobrancas", a.sindico) - antes).single()
        }
        val minhaCobranca = cobrar(minha)
        val outraCobranca = cobrar(outra)
        fun pagar(cobranca: Long, conferente: Pessoa, quem: Pessoa = a.sindico) = status("POST", "/api/pagamentos", quem,
            """{"cobrancaId":$cobranca,"valor":100,"dataPagamento":"$hoje","formaPagamento":"PIX","confirmadoPorId":${conferente.id}}""")
        assertEquals(403, pagar(minhaCobranca, a.morador))
        assertEquals(201, pagar(minhaCobranca, a.sindico))
        assertEquals(201, pagar(outraCobranca, a.sindico))

        assertEquals(setOf(minhaCobranca), ids("/api/cobrancas", a.morador))
        val meus = ler("/api/pagamentos", a.morador)
        assertEquals(listOf(minhaCobranca), meus.map { it.get("cobrancaId").asLong() })
        val pagamento = meus.single().get("id").asLong()
        assertEquals(403, pagar(minhaCobranca, a.morador, a.morador))
        assertEquals(403, status("DELETE", "/api/pagamentos/$pagamento", a.morador))
        assertEquals(403, status("GET", "/api/despesas", a.morador))
        for (rota in listOf("/api/cobrancas", "/api/pagamentos", "/api/despesas")) {
            assertEquals(403, status("GET", rota, a.porteiro), rota)
        }
        val doPorteiro = ler("/api/menu?condominioId=${a.id}", a.porteiro).map { it.get("id").asText() }
        for (item in listOf("cobrancas", "pagamentos", "despesas", "reservas", "usuarios", "ocupacoes")) {
            assertFalse(item in doPorteiro, item)
        }
        val vizinho = ler("/api/usuarios", a.porteiro).first { it.get("id").asLong() == a.morador.id }
        assertEquals("", vizinho.get("cpf").asText())
        assertEquals("", vizinho.get("email").asText())
    }

    @Test
    fun sindicoExcluiEncomendaEArquivaSomenteOProprioCondominio() {
        val a = cenario("exc-a")
        val b = cenario("exc-b")
        val unidade = ler("/api/apartamentos", a.morador).single().get("id").asLong()
        val ontem = LocalDateTime.now().minusDays(1).withNano(0)
        val encomenda = criado("/api/portal/encomendas", a.porteiro,
            """{"apartamentoId":"$unidade","codigo":"CX-1","descricao":"Caixa","recebidaEm":"$ontem"}""")
        assertEquals(403, status("DELETE", "/api/encomendas/$encomenda", a.porteiro))
        assertEquals(404, status("DELETE", "/api/encomendas/$encomenda", b.sindico))
        assertEquals(204, status("DELETE", "/api/portal/encomendas/$encomenda", a.sindico))

        assertEquals(403, status("DELETE", "/api/condominios/${a.id}", a.porteiro))
        assertEquals(404, status("DELETE", "/api/condominios/${a.id}", b.sindico))
        assertEquals(200, status("DELETE", "/api/condominios/${a.id}", a.sindico))
        assertFalse(a.id in ids("/api/condominios/busca?q=exc-a", b.morador))
    }

    @Test
    fun cadaContaAlteraSomenteASiMesmaEOUltimoSindicoNaoSeDesativa() {
        val a = cenario("conta-a")
        val b = cenario("conta-b")
        val corpo = """{"nome":"Nome Trocado","cpf":"58000000001"}"""
        assertEquals(403, status("PUT", "/api/usuarios/${a.morador.id}", a.sindico, corpo))
        assertEquals(403, status("PUT", "/api/usuarios/${a.morador.id}", b.morador, corpo))
        assertEquals(200, status("PUT", "/api/usuarios/${a.morador.id}", a.morador, corpo))
        assertEquals(403, status("DELETE", "/api/usuarios/${a.morador.id}", a.sindico))
        val ultimo = chamar("DELETE", "/api/usuarios/${a.sindico.id}", a.sindico)
        assertEquals(409, ultimo.status, ultimo.corpo)
        assertEquals(200, status("DELETE", "/api/usuarios/${a.morador.id}", a.morador))
        assertEquals("Esta conta está desativada.", entrar(a.morador.email).json.get("mensagem").asText())
    }

    @Test
    fun sindicoDefinePapeisApenasDeMembrosDoProprioCondominio() {
        val fundador = pessoa("dono")
        val id = criado("/api/portal/condominios", fundador,
            """{"nome":"Papéis","rua":"Rua","numero":"1","bairro":"Centro","cidade":"SP","cnpj":"59000000000101"}""")
        val condominio = condominios.findById(id).orElseThrow()
        val membro = membro("ajudante", condominio, PORTARIA)
        val estranho = pessoa("estranho")
        val outro = cenario("papel-b")
        fun papel(alvo: Pessoa, quem: Pessoa, papel: String, onde: Long = id) = chamar(
            "PUT", "/api/usuarios/${alvo.id}/papeis", quem, """{"papel":"$papel","condominioId":$onde}"""
        )
        assertEquals(400, papel(membro, fundador, "ADMIN").status)
        val semVinculo = papel(estranho, fundador, "PORTARIA")
        assertEquals(409, semVinculo.status, semVinculo.corpo)
        assertEquals(403, papel(membro, outro.sindico, "MORADOR").status)
        assertEquals(403, papel(fundador, fundador, "MORADOR").status)
        assertEquals(200, papel(membro, fundador, "SINDICO").status)
        assertEquals(403, papel(fundador, membro, "MORADOR").status)
        val vinculoDoFundador = ler("/api/portal/membros", membro).get("content")
            .first { it.get("tituloExibicao").asText().startsWith("Pessoa dono") }
        assertEquals(0, vinculoDoFundador.get("acoes").size())
        assertEquals(403, status("POST", "/api/portal/membros/${vinculoDoFundador.get("id").asLong()}/acoes/suspender", membro, "{}"))
        assertEquals(200, papel(membro, fundador, "PORTARIA").status)
    }

    @Test
    fun sindicoCadastraMoradorEPorteiroSomenteNoProprioCondominio() {
        val a = cenario("cad-a")
        val b = cenario("cad-b")
        val unidadeA = unidade(a.condominio, 303).id!!
        val unidadeB = unidade(b.condominio, 303).id!!
        val rota = "/api/condominios/${a.id}/usuarios"
        fun dados(email: String, cpf: String, papel: String, unidade: Long? = null) =
            """{"nome":"Pessoa Cadastrada","cpf":"$cpf","email":"$email","senha":"$senha","papel":"$papel","apartamentoId":$unidade}"""
        val morador = dados("novo.morador@example.test", "58100000001", "MORADOR", unidadeA)
        assertEquals(403, status("POST", rota, a.porteiro, morador))
        assertEquals(403, status("POST", rota, b.sindico, morador))
        val id = criado(rota, a.sindico, morador)
        assertTrue(id in ids("/api/usuarios", a.sindico))
        val acesso = ler("/api/usuarios/me", Pessoa(id, "", entrar("novo.morador@example.test").corpo))
        assertEquals(listOf("MORADOR"), acesso.get("condominios").single().get("papeis").map { it.asText() })
        assertEquals(unidadeA, acesso.get("vinculos").single().get("apartamentoId").asLong())

        val repetido = chamar("POST", rota, a.sindico, dados("novo.morador@example.test", "58100000002", "PORTARIA"))
        assertEquals(409, repetido.status)
        assertEquals("O e-mail informado já está cadastrado.", mensagem(repetido))
        assertEquals(400, status("POST", rota, a.sindico, dados("x@example.test", "58100000003", "SINDICO")))
        assertEquals(400, status("POST", rota, a.sindico, dados("y@example.test", "58100000004", "MORADOR", unidadeB)))
        assertNull(usuarios.findByEmail("y@example.test"))
        assertEquals(201, status("POST", rota, a.sindico, dados("porteiro.novo@example.test", "58100000005", "PORTARIA")))
    }
}
