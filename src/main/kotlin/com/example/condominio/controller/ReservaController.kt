package com.example.condominio.controller

import org.springframework.web.server.ResponseStatusException
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import com.example.condominio.dto.ReservaDTORequest
import com.example.condominio.dto.ReservaDTOResponse
import com.example.condominio.mapper.ReservaMapper
import com.example.condominio.service.ReservaService
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@Tag(name = "Reservas", description = "Reservas das áreas comuns")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses(
    ApiResponse(responseCode = "403", description = "Sem token JWT válido ou papel do usuário sem permissão para este endpoint")
)
@RequestMapping("/api/reservas")
class ReservaController(
    private val service: ReservaService,
    private val mapper: ReservaMapper
) {

    @Operation(summary = "Lista reservas", description = "Retorna todos os registros de reservas.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Lista de reservas")
    )
    @GetMapping
    fun lerTodos(): List<ReservaDTOResponse> {
        return service.lerTodos().map { mapper.toResponse(it) }
    }

    @Operation(summary = "Busca reserva por id", description = "Retorna a reserva com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Reserva encontrada"),
        ApiResponse(responseCode = "404", description = "Reserva não encontrada")
    )
    @GetMapping("/{id}")
    fun lerPorId(@PathVariable("id") id: Long): ResponseEntity<ReservaDTOResponse> {
        val reserva = service.lerPorId(id)
            ?: return ResponseEntity.status(404).build()
        return ResponseEntity.ok(mapper.toResponse(reserva))
    }

    @Operation(summary = "Cadastra nova reserva", description = "Cria uma reserva a partir dos dados enviados.")
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Reserva cadastrada"),
        ApiResponse(responseCode = "400", description = "Dados inválidos (campos obrigatórios ou formato)"),
        ApiResponse(responseCode = "500", description = "Erro interno ao salvar")
    )
    @PostMapping
    fun cadastrar(@Valid @RequestBody reservaDto: ReservaDTORequest): ResponseEntity<String> {
        return try {
            service.cadastrar(mapper.toModel(reservaDto))
            ResponseEntity.status(201).body("Reserva salva com sucesso")
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao salvar a reserva")
        }
    }

    @Operation(summary = "Atualiza reserva", description = "Atualiza os dados da reserva com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Reserva atualizada"),
        ApiResponse(responseCode = "400", description = "Dados inválidos"),
        ApiResponse(responseCode = "404", description = "Reserva não encontrada"),
        ApiResponse(responseCode = "500", description = "Erro interno ao atualizar")
    )
    @PutMapping("/{id}")
    fun atualizar(
        @PathVariable("id") id: Long,
        @Valid @RequestBody reservaDto: ReservaDTORequest
    ): ResponseEntity<String> {
        return try {
            if (service.atualizar(id, mapper.toModel(reservaDto))) {
                ResponseEntity.status(200).body("Reserva atualizada com sucesso")
            } else {
                ResponseEntity.status(404).body("Reserva com id: $id não foi encontrada")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao atualizar a reserva")
        }
    }

    @Operation(summary = "Remove reserva", description = "Remove a reserva com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Reserva removida"),
        ApiResponse(responseCode = "404", description = "Reserva não encontrada"),
        ApiResponse(responseCode = "500", description = "Erro interno ao remover")
    )
    @DeleteMapping("/{id}")
    fun apagar(@PathVariable("id") id: Long): ResponseEntity<String> {
        return try {
            if (service.apagar(id)) {
                ResponseEntity.status(200).body("Reserva removida com sucesso")
            } else {
                ResponseEntity.status(404).body("Reserva com id: $id não foi encontrada")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao remover a reserva")
        }
    }

    @Operation(summary = "Busca reservas por motivo", description = "Retorna reservas que correspondem ao motivo informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Registros encontrados"),
        ApiResponse(responseCode = "404", description = "Nenhum registro encontrado")
    )
    @GetMapping("/busca/{motivo}")
    fun buscarPorMotivo(
        @PathVariable("motivo") motivo: String
    ): ResponseEntity<List<ReservaDTOResponse>> {

        val resultado = service.buscarPorMotivo(motivo)

        if (resultado.isEmpty()) {
            return ResponseEntity.notFound().build()
        }

        val resposta = resultado.map {
            mapper.toResponse(it)
        }

        return ResponseEntity.ok(resposta)
    }
}