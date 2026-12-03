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
import java.util.UUID

/** Cadastro, ativação e consulta de equipamentos entre dois condomínios. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = [
    "spring.datasource.url=jdbc:h2:mem:cadastro-dispositivos;MODE=MySQL;DB_CLOSE_DELAY=-1"
])
class DispositivosMultiTenantTests : ApoioDeTeste() {

    @Autowired private lateinit var dispositivos: DispositivoRepository
    @Autowired private lateinit var ativacoes: AtivacaoDispositivoRepository

    private fun estoque(admin: Pessoa, deviceId: String, codigo: String) = criado(
        "/admin/dispositivos", admin,
        """{"identificadorExterno":"$deviceId","numeroSerie":"SN-$deviceId","codigoAtivacao":"$codigo"}"""
    )

    private fun ativacao(deviceId: String, codigo: String) =
        """{"identificadorExterno":"$deviceId","codigoAtivacao":"$codigo","localizacao":"Portaria"}"""

    @Test
    fun cadastroAtivacaoConfiguracaoEIsolamento() {
        val a = condominio("IoT A", "70000000000101")
        val b = condominio("IoT B", "70000000000102")
        val admin = administrador()
        val sindicoA = membro("sindico-iot-a", a, SINDICO)
        val porteiroA = membro("porteiro-iot-a", a, PORTARIA)
        val moradorA = membro("morador-iot-a", a, MORADOR, unidade(a, 101))
        val sindicoB = membro("sindico-iot-b", b, SINDICO)
        val porteiroB = membro("porteiro-iot-b", b, PORTARIA)
        val baseA = "/api/condominios/${a.id}/dispositivos"
        val baseB = "/api/condominios/${b.id}/dispositivos"
        val codigo = UUID.randomUUID().toString()

        // Só a plataforma autoriza equipamentos.
        assertEquals(403, status("POST", "/admin/dispositivos", sindicoA,
            """{"identificadorExterno":"esp-x","numeroSerie":"X","codigoAtivacao":"$codigo"}"""))
        assertEquals(400, status("POST", "/admin/dispositivos", admin,
            """{"identificadorExterno":"a/b","numeroSerie":"Y","codigoAtivacao":"curto"}"""))
        val id = estoque(admin, "esp-a-01", codigo)
        assertFalse(dispositivos.findById(id).orElseThrow().codigoAtivacaoHash!!.contains(codigo))
        assertEquals(409, status("POST", "/admin/dispositivos", admin,
            """{"identificadorExterno":"esp-a-01","numeroSerie":"outra","codigoAtivacao":"$codigo"}"""))

        // Em estoque, não aparece para condomínio nenhum.
        assertTrue(ids(baseA, sindicoA).isEmpty())
        assertEquals(403, status("POST", "$baseA/ativar", porteiroA, ativacao("esp-a-01", codigo)))
        assertEquals(403, status("POST", "$baseA/ativar", moradorA, ativacao("esp-a-01", codigo)))
        assertEquals(403, status("POST", "$baseA/ativar", admin, ativacao("esp-a-01", codigo)))
        assertEquals(403, status("POST", "$baseA/ativar", sindicoB, ativacao("esp-a-01", codigo)))
        assertEquals(400, status("POST", "$baseA/ativar", sindicoA, ativacao("esp-a-01", "codigo-errado")))
        assertEquals(400, status("POST", "$baseA/ativar", sindicoA, ativacao("nao-existe", codigo)))

        val ativado = chamar("POST", "$baseA/ativar", sindicoA, ativacao("esp-a-01", codigo))
        assertEquals(200, ativado.status, ativado.corpo)
        assertEquals("esp-a-01", ativado.json["nome"].asText(), "nome inicial é o deviceId")
        assertEquals("ATIVADO", ativado.json["statusAtivacao"].asText())
        assertEquals("DESCONHECIDA", ativado.json["conectividade"].asText())
        assertEquals("LUMEN_ACCESS", ativado.json["produto"]["codigo"].asText())
        assertFalse(ativado.corpo.contains(codigo))
        assertEquals(409, status("POST", "$baseB/ativar", sindicoB, ativacao("esp-a-01", codigo)))

        // Portaria consulta; só o síndico configura; o deviceId não muda.
        assertEquals(setOf(id), ids(baseA, porteiroA))
        assertEquals(403, status("GET", baseA, moradorA))
        assertEquals(403, status("GET", baseA, admin))
        assertEquals(403, status("GET", baseA, porteiroB))
        assertEquals(404, status("GET", "$baseB/$id", porteiroB))
        val novoNome = """{"nome":"Portão social","localizacao":"Entrada"}"""
        assertEquals(403, status("PUT", "$baseA/$id", porteiroA, novoNome))
        assertEquals(404, status("PUT", "$baseB/$id", sindicoB, novoNome))
        val editado = chamar("PUT", "$baseA/$id", sindicoA, novoNome)
        assertEquals(200, editado.status, editado.corpo)
        assertEquals("Portão social", editado.json["nome"].asText())
        assertEquals("esp-a-01", editado.json["deviceId"].asText())

        // Desativado continua do condomínio; outro só o recebe depois de a plataforma liberar.
        assertEquals(200, status("POST", "$baseA/$id/desativar", sindicoA))
        assertEquals(409, status("POST", "$baseA/$id/desativar", sindicoA))
        assertEquals(409, status("POST", "$baseB/ativar", sindicoB, ativacao("esp-a-01", codigo)))
        val outro = UUID.randomUUID().toString()
        assertEquals(200, status("POST", "/admin/dispositivos/$id/liberar", admin, """{"codigoAtivacao":"$outro"}"""))
        assertEquals(400, status("POST", "$baseB/ativar", sindicoB, ativacao("esp-a-01", codigo)))
        assertEquals(200, status("POST", "$baseB/ativar", sindicoB, ativacao("esp-a-01", outro)))
        assertTrue(ids(baseA, sindicoA).isEmpty())
        assertEquals(2, ativacoes.findAllByDispositivoIdOrderByAtivadoEm(id).size)
    }

    @Test
    fun condominioSemEquipamentoOuNaoVerificado() {
        val pendente = condominio("IoT pendente", "70000000000103", StatusVerificacao.PENDENTE)
        val sindico = membro("sindico-iot-p", pendente, SINDICO)
        assertEquals(403, status("GET", "/api/condominios/${pendente.id}/dispositivos", sindico))
        // O gerenciamento manual de visitantes não depende de equipamento.
        assertEquals(201, status("POST", "/api/condominios/${pendente.id}/visitantes", sindico,
            """{"nome":"Visita manual","documento":"D-123456"}"""))
        assertEquals(200, status("GET", "/api/produtos-iot", sindico))
    }
}
