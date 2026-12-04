package com.example.condominio

import com.example.condominio.model.PapelCondominio.MORADOR
import com.example.condominio.model.PapelCondominio.PORTARIA
import com.example.condominio.model.PapelCondominio.SINDICO
import com.example.condominio.model.StatusVerificacao
import com.example.condominio.repository.AtivacaoDispositivoRepository
import com.example.condominio.repository.DispositivoRepository
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:cadastro-dispositivos;MODE=MySQL;DB_CLOSE_DELAY=-1"
])
class DispositivosMultiTenantTests : ApoioDeTeste() {

    @Autowired private lateinit var dispositivos: DispositivoRepository
    @Autowired private lateinit var ativacoes: AtivacaoDispositivoRepository

    private fun associacao(deviceId: String) = """{"identificadorExterno":"$deviceId","localizacao":"Portaria"}"""

    @Test
    fun associacaoConfiguracaoEIsolamento() {
        val a = condominio("IoT A", "70000000000101")
        val b = condominio("IoT B", "70000000000102")
        val antigoAdmin = contaDeAntigoAdministrador()
        val sindicoA = membro("sindico-iot-a", a, SINDICO)
        val porteiroA = membro("porteiro-iot-a", a, PORTARIA)
        val moradorA = membro("morador-iot-a", a, MORADOR, unidade(a, 101))
        val sindicoB = membro("sindico-iot-b", b, SINDICO)
        val porteiroB = membro("porteiro-iot-b", b, PORTARIA)
        val baseA = "/api/condominios/${a.id}/dispositivos"
        val baseB = "/api/condominios/${b.id}/dispositivos"

        assertTrue(ids(baseA, sindicoA).isEmpty())
        for (quem in listOf(porteiroA, moradorA, antigoAdmin, sindicoB)) {
            assertEquals(403, status("POST", baseA, quem, associacao("esp-a-01")), quem.email)
        }
        assertEquals(400, status("POST", baseA, sindicoA, associacao("a/b")))

        val associado = chamar("POST", baseA, sindicoA, associacao("esp-a-01"))
        assertEquals(201, associado.status, associado.corpo)
        val id = associado.json["id"].asLong()
        assertEquals("esp-a-01", associado.json["nome"].asText(), "nome inicial é o deviceId")
        assertEquals("ATIVADO", associado.json["statusAtivacao"].asText())
        assertEquals("DESCONHECIDA", associado.json["conectividade"].asText())
        assertEquals("LUMEN_ACCESS", associado.json["produto"]["codigo"].asText())
        assertNull(dispositivos.findById(id).orElseThrow().codigoAtivacaoHash)
        assertEquals(409, status("POST", baseB, sindicoB, associacao("esp-a-01")))
        assertEquals(409, status("POST", baseA, sindicoA, associacao("esp-a-01")))

        assertEquals(setOf(id), ids(baseA, porteiroA))
        assertEquals(403, status("GET", baseA, moradorA))
        assertEquals(403, status("GET", baseA, antigoAdmin))
        assertEquals(403, status("GET", baseA, porteiroB))
        assertEquals(404, status("GET", "$baseB/$id", porteiroB))
        val novoNome = """{"nome":"Portão social","localizacao":"Entrada"}"""
        assertEquals(403, status("PUT", "$baseA/$id", porteiroA, novoNome))
        assertEquals(404, status("PUT", "$baseB/$id", sindicoB, novoNome))
        val editado = chamar("PUT", "$baseA/$id", sindicoA, novoNome)
        assertEquals(200, editado.status, editado.corpo)
        assertEquals("Portão social", editado.json["nome"].asText())
        assertEquals("esp-a-01", editado.json["deviceId"].asText())

        assertEquals(200, status("POST", "$baseA/$id/desativar", sindicoA))
        assertEquals(409, status("POST", "$baseA/$id/desativar", sindicoA))
        assertEquals(409, status("POST", baseB, sindicoB, associacao("esp-a-01")), "desativado continua no condomínio")
        assertEquals(403, status("DELETE", "$baseA/$id", porteiroA))
        assertEquals(404, status("DELETE", "$baseB/$id", sindicoB))
        assertEquals(204, status("DELETE", "$baseA/$id", sindicoA))
        assertEquals(201, status("POST", baseB, sindicoB, associacao("esp-a-01")))
        assertTrue(ids(baseA, sindicoA).isEmpty())
        assertEquals(2, ativacoes.findAllByDispositivoIdOrderByAtivadoEm(id).size)
    }

    @Test
    fun condominioAntigoSemVerificacaoFuncionaEOSuspensoNao() {
        val antigo = condominio("IoT antigo", "70000000000103", StatusVerificacao.PENDENTE)
        val sindico = membro("sindico-iot-p", antigo, SINDICO)
        assertEquals(200, status("GET", "/api/condominios/${antigo.id}/dispositivos", sindico))
        assertEquals(201, status("POST", "/api/condominios/${antigo.id}/visitantes", sindico,
            """{"nome":"Visita manual","documento":"D-123456"}"""))
        assertEquals(200, status("GET", "/api/produtos-iot", sindico))

        val suspenso = condominio("IoT suspenso", "70000000000104", StatusVerificacao.SUSPENSO)
        val outro = membro("sindico-iot-s", suspenso, SINDICO)
        assertEquals(403, status("GET", "/api/condominios/${suspenso.id}/dispositivos", outro))
    }
}
