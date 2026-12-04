package com.example.condominio.controller

import com.example.condominio.dto.*
import com.example.condominio.model.StatusVisita
import com.example.condominio.service.VisitaService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.*
import java.time.Instant
import java.time.LocalDate

@RestController
@Tag(name = "Visitas")
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/condominios/{cid}/visitas")
class VisitaController(private val service: VisitaService) {
    @GetMapping
    fun lerTodos(@PathVariable cid: Long, @RequestParam status: StatusVisita?, @RequestParam apartamentoId: Long?,
               @RequestParam visitanteId: Long?, @RequestParam de: Instant?, @RequestParam ate: Instant?) =
        service.lerTodos(cid, status, apartamentoId, visitanteId, de, ate)

    @GetMapping("/esperadas")
    fun esperadas(@PathVariable cid: Long, @RequestParam data: LocalDate?) = service.consultarEsperadas(cid, data)

    @GetMapping("/{id}")
    fun lerPorId(@PathVariable cid: Long, @PathVariable id: Long) = service.lerPorId(cid, id)

    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    fun autorizar(@PathVariable cid: Long, @Valid @RequestBody dto: VisitaDTORequest) = service.autorizar(cid, dto)

    @PostMapping("/{id}/cancelar")
    fun cancelar(@PathVariable cid: Long, @PathVariable id: Long, @Valid @RequestBody(required = false) dto: MotivoVisitaDTORequest?) =
        service.cancelar(cid, id, dto?.motivo)

    @PostMapping("/{id}/recusar")
    fun recusar(@PathVariable cid: Long, @PathVariable id: Long, @Valid @RequestBody dto: MotivoVisitaDTORequest) =
        service.recusar(cid, id, dto.motivo)

    @Operation(summary = "Decisão do porteiro: autoriza a entrada, sem registrá-la nem acionar o equipamento")
    @PostMapping("/{id}/autorizar")
    fun liberar(@PathVariable cid: Long, @PathVariable id: Long) = service.liberar(cid, id)

    @Operation(summary = "Registra a entrada efetiva de uma visita autorizada pela portaria")
    @PostMapping("/{id}/entrada")
    fun entrada(@PathVariable cid: Long, @PathVariable id: Long) = service.entrada(cid, id)

    @PostMapping("/{id}/saida")
    fun saida(@PathVariable cid: Long, @PathVariable id: Long) = service.saida(cid, id)
}
