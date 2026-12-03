package com.example.condominio.portal

import com.example.condominio.model.PapelCondominio
import com.example.condominio.security.naoEncontrado
import com.example.condominio.service.AutorizacaoCondominioService
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

/** `/api/vinculos` é atendido aqui porque o portal o trata como mais um recurso. */
@RestController
@Tag(name = "Portal", description = "Menu e recursos no formato genérico do portal autenticado")
@SecurityRequirement(name = "bearerAuth")
class PortalController(
    recursos: List<RecursoPortal>,
    itens: List<ItemDeMenu>,
    private val autorizacao: AutorizacaoCondominioService
) {
    // Os recursos do portal também são itens de menu; os demais itens abrem telas próprias do cliente.
    private val ordenados = itens.sortedBy { it.ordem }
    private val porId = recursos.associateBy { it.id }

    private fun recurso(id: String) = porId[id] ?: throw naoEncontrado("Serviço não disponível")

    @GetMapping("/api/menu")
    fun menu(
        @RequestParam(name = "condominioId", required = false) condominioId: Long?,
        @RequestParam(name = "perfil", required = false) perfil: String?
    ): List<ItemMenu> {
        val admin = autorizacao.ehAdminPlataforma()
        val papeis = condominioId?.let(autorizacao::papeis).orEmpty()
        // O perfil escolhido na tela só pode reduzir o que a conta já tem.
        val escolhido = PapelCondominio.entries.find { it.name == perfil }?.takeIf { it in papeis }
        val contexto = if (escolhido != null) ContextoMenu(condominioId, setOf(escolhido), false, admin)
        else ContextoMenu(condominioId, papeis, admin)
        return ordenados.mapNotNull { it.menu(contexto) }
    }

    @GetMapping("/api/portal/{recurso}", "/api/{recurso:vinculos}")
    fun listar(
        @PathVariable("recurso") nome: String,
        @RequestParam(name = "pagina", defaultValue = "0") pagina: Int,
        @RequestParam(name = "tamanho", defaultValue = "12") tamanho: Int,
        @RequestParam(name = "q", defaultValue = "") busca: String,
        @RequestParam(name = "status", defaultValue = "") status: String,
        @RequestParam(name = "condominioId", required = false) condominioId: Long?
    ): Map<String, Any> {
        // Os volumes desta etapa permitem filtrar em memória o que já veio restrito pela sessão.
        val registros = recurso(nome).listar().filter {
            (condominioId == null || it.condominioId == null || it.condominioId == condominioId) &&
                (status.isBlank() || it.status.equals(status, ignoreCase = true)) &&
                it.corresponde(busca)
        }
        val porPagina = tamanho.coerceIn(1, 100)
        val inicio = (pagina.coerceAtLeast(0).toLong() * porPagina).coerceAtMost(registros.size.toLong()).toInt()
        return mapOf("content" to registros.drop(inicio).take(porPagina).map { it.json() }, "total" to registros.size)
    }

    @GetMapping("/api/portal/{recurso}/{id}", "/api/{recurso:vinculos}/{id}")
    fun detalhar(@PathVariable("recurso") nome: String, @PathVariable("id") id: Long): Map<String, Any?> =
        (recurso(nome).detalhar(id) ?: throw naoEncontrado()).json()

    @PostMapping("/api/portal/{recurso}", "/api/{recurso:vinculos}")
    fun criar(@PathVariable("recurso") nome: String, @RequestBody dados: Map<String, Any?>): ResponseEntity<Map<String, Long>> =
        ResponseEntity.status(201).body(mapOf("id" to recurso(nome).criar(DadosPortal(dados))))

    @PutMapping("/api/portal/{recurso}/{id}", "/api/{recurso:vinculos}/{id}")
    fun atualizar(
        @PathVariable("recurso") nome: String, @PathVariable("id") id: Long, @RequestBody dados: Map<String, Any?>
    ): ResponseEntity<Void> {
        recurso(nome).atualizar(id, DadosPortal(dados))
        return ResponseEntity.noContent().build()
    }

    @DeleteMapping("/api/portal/{recurso}/{id}", "/api/{recurso:vinculos}/{id}")
    fun excluir(@PathVariable("recurso") nome: String, @PathVariable("id") id: Long): ResponseEntity<Void> {
        recurso(nome).excluir(id)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/api/portal/{recurso}/{id}/acoes/{operacao}", "/api/{recurso:vinculos}/{id}/acoes/{operacao}")
    fun agir(
        @PathVariable("recurso") nome: String, @PathVariable("id") id: Long,
        @PathVariable("operacao") operacao: String, @RequestBody(required = false) dados: Map<String, Any?>?
    ): ResponseEntity<Void> {
        recurso(nome).agir(id, operacao, DadosPortal(dados.orEmpty()))
        return ResponseEntity.noContent().build()
    }
}
