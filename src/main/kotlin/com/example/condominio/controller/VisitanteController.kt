package com.example.condominio.controller

import com.example.condominio.dto.VisitanteDTORequest
import com.example.condominio.security.acessoNegado
import com.example.condominio.service.VisitanteService
import io.swagger.v3.oas.annotations.Hidden
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*

@RestController
@Tag(name = "Visitantes")
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/condominios/{cid}/visitantes")
class VisitanteController(private val service: VisitanteService) {
    @GetMapping
    fun lerTodos(@PathVariable cid: Long, @RequestParam(defaultValue = "") q: String) = service.lerTodos(cid, q)

    @GetMapping("/{id}")
    fun lerPorId(@PathVariable cid: Long, @PathVariable id: Long) = service.lerPorId(cid, id)

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    fun cadastrar(@PathVariable cid: Long, @Valid @RequestBody dto: VisitanteDTORequest) = service.cadastrar(cid, dto)

    @PutMapping("/{id}")
    fun atualizar(@PathVariable cid: Long, @PathVariable id: Long, @Valid @RequestBody dto: VisitanteDTORequest) =
        service.atualizar(cid, id, dto)

    @DeleteMapping("/{id}")
    fun apagar(@PathVariable cid: Long, @PathVariable id: Long) = service.apagar(cid, id)
}

@Hidden
@RestController
class VisitanteLegadoController {
    @RequestMapping("/api/visitantes", "/api/visitantes/**")
    fun bloqueado(): Unit = throw acessoNegado("Use a rota de visitantes do condomínio")
}
