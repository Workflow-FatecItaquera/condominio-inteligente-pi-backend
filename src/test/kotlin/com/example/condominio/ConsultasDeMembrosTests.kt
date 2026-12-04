package com.example.condominio

import com.example.condominio.model.*
import jakarta.persistence.EntityManagerFactory
import org.hibernate.SessionFactory
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:consultas-membros;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.jpa.properties.hibernate.generate_statistics=true"
])
class ConsultasDeMembrosTests : ApoioDeTeste() {

    @Autowired private lateinit var fabrica: EntityManagerFactory

    private fun consultas(acao: () -> Unit): Long {
        val estatisticas = fabrica.unwrap(SessionFactory::class.java).statistics
        estatisticas.clear()
        acao()
        return estatisticas.prepareStatementCount
    }

    /** Contra um banco remoto cada consulta custa uma ida e volta: a lista não pode consultar por membro. */
    @Test
    fun listaDeMembrosNaoConsultaOBancoParaCadaPessoa() {
        val local = condominio("Vila Consulta", "12000000000301")
        val vizinho = condominio("Vila Vizinha", "12000000000302")
        val sindico = membro("sindico-c", local, PapelCondominio.SINDICO)
        membro("morador-c1", local, PapelCondominio.MORADOR, unidade(local, 101))
        membro("sindico-v", vizinho, PapelCondominio.SINDICO)
        val caminho = "/api/portal/membros?condominioId=${local.id}&status=Ativo"

        val comDois = consultas { assertEquals(2, ler(caminho, sindico).get("total").asInt()) }
        (2..5).forEach { membro("morador-c$it", local, PapelCondominio.MORADOR, unidade(local, 100 + it)) }
        var lista = ler(caminho, sindico)
        val comSeis = consultas { lista = ler(caminho, sindico) }

        assertEquals(6, lista.get("total").asInt())
        assertEquals(comDois, comSeis, "consultas com 2 membros: $comDois; com 6: $comSeis")
        val primeiro = lista.get("content").first { it.get("tituloExibicao").asText().startsWith("Pessoa morador-c1 ") }
        assertEquals("MORADOR", primeiro.get("papeis").asText())
        assertEquals("Bloco A · 101", primeiro.get("unidades").asText())
        assertEquals(listOf("suspender", "encerrar"), primeiro.get("acoes").map { it.asText() })
        val proprio = lista.get("content").first { it.get("tituloExibicao").asText().startsWith("Pessoa sindico-c ") }
        assertEquals(0, proprio.get("acoes").size())
    }
}
