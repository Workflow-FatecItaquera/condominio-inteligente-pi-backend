package com.example.condominio.controller

import com.example.condominio.dto.FormularioDTORequest
import com.example.condominio.dto.ItemMenuDTOResponse
import com.example.condominio.dto.PaginaDTOResponse
import com.example.condominio.security.naoEncontrado
import com.example.condominio.service.MenuService
import com.example.condominio.service.PortalService
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@Tag(name = "Portal", description = "Menu e recursos no formato das telas genéricas do aplicativo")
@SecurityRequirement(name = "bearerAuth")
class PortalController(
    private val service: PortalService,
    private val menuService: MenuService
) {

    @GetMapping("/api/menu")
    fun menu(
        @RequestParam(name = "condominioId", required = false) condominioId: Long?,
        @RequestParam(name = "perfil", required = false) perfil: String?
    ): List<ItemMenuDTOResponse> = menuService.montar(condominioId, perfil)

    @GetMapping("/api/portal/{recurso}", "/api/{recurso:vinculos}")
    fun lerTodos(
        @PathVariable("recurso") recurso: String,
        @RequestParam(name = "pagina", defaultValue = "0") pagina: Int,
        @RequestParam(name = "tamanho", defaultValue = "12") tamanho: Int,
        @RequestParam(name = "q", defaultValue = "") busca: String,
        @RequestParam(name = "status", defaultValue = "") status: String,
        @RequestParam(name = "condominioId", required = false) condominioId: Long?
    ): PaginaDTOResponse<Map<String, Any?>> {
        val registros = service.lerTodos(recurso).filter {
            (condominioId == null || it.condominioId == null || it.condominioId == condominioId) &&
                (status.isBlank() || it.status.equals(status, ignoreCase = true)) &&
                it.corresponde(busca)
        }
        val porPagina = tamanho.coerceIn(1, 100)
        val inicio = (pagina.coerceAtLeast(0).toLong() * porPagina).coerceAtMost(registros.size.toLong()).toInt()
        return PaginaDTOResponse(registros.drop(inicio).take(porPagina).map { it.json() }, registros.size.toLong())
    }

    @GetMapping("/api/portal/{recurso}/{id}", "/api/{recurso:vinculos}/{id}")
    fun lerPorId(@PathVariable("recurso") recurso: String, @PathVariable("id") id: Long): Map<String, Any?> =
        (service.lerPorId(recurso, id) ?: throw naoEncontrado()).json()

    @PostMapping("/api/portal/{recurso}", "/api/{recurso:vinculos}")
    fun cadastrar(
        @PathVariable("recurso") recurso: String, @RequestBody dados: Map<String, Any?>
    ): ResponseEntity<Map<String, Long>> =
        ResponseEntity.status(201).body(mapOf("id" to service.cadastrar(recurso, FormularioDTORequest(dados))))

    @PutMapping("/api/portal/{recurso}/{id}", "/api/{recurso:vinculos}/{id}")
    fun atualizar(
        @PathVariable("recurso") recurso: String, @PathVariable("id") id: Long, @RequestBody dados: Map<String, Any?>
    ): ResponseEntity<Void> {
        service.atualizar(recurso, id, FormularioDTORequest(dados))
        return ResponseEntity.noContent().build()
    }

    @DeleteMapping("/api/portal/{recurso}/{id}", "/api/{recurso:vinculos}/{id}")
    fun apagar(@PathVariable("recurso") recurso: String, @PathVariable("id") id: Long): ResponseEntity<Void> {
        service.apagar(recurso, id)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/api/portal/{recurso}/{id}/acoes/{operacao}", "/api/{recurso:vinculos}/{id}/acoes/{operacao}")
    fun executar(
        @PathVariable("recurso") recurso: String, @PathVariable("id") id: Long,
        @PathVariable("operacao") operacao: String, @RequestBody(required = false) dados: Map<String, Any?>?
    ): ResponseEntity<Void> {
        service.executar(recurso, id, operacao, FormularioDTORequest(dados.orEmpty()))
        return ResponseEntity.noContent().build()
    }
}
