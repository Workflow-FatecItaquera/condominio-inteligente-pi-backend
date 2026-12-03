package com.example.condominio.controller

import org.springframework.web.server.ResponseStatusException
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import com.example.condominio.dto.EncomendaDTORequest
import com.example.condominio.dto.EncomendaDTOResponse
import com.example.condominio.mapper.EncomendaMapper
import com.example.condominio.service.EncomendaService
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@Tag(name = "Encomendas", description = "Controle de encomendas recebidas na portaria")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses(
    ApiResponse(responseCode = "403", description = "Sem token JWT válido ou papel do usuário sem permissão para este endpoint")
)
@RequestMapping("/api/encomendas")
class EncomendaController(
    private val service: EncomendaService,
    private val mapper: EncomendaMapper
) {

    @Operation(summary = "Lista encomendas", description = "Retorna todos os registros de encomendas.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Lista de encomendas")
    )
    @GetMapping
    fun lerTodos(): List<EncomendaDTOResponse> {
        return service.lerTodos().map { mapper.toResponse(it) }
    }

    @Operation(summary = "Busca encomenda por id", description = "Retorna a encomenda com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Encomenda encontrada"),
        ApiResponse(responseCode = "404", description = "Encomenda não encontrada")
    )
    @GetMapping("/{id}")
    fun lerPorId(@PathVariable("id") id: Long): ResponseEntity<EncomendaDTOResponse> {
        val encomenda = service.lerPorId(id)
            ?: return ResponseEntity.status(404).build()
        return ResponseEntity.ok(mapper.toResponse(encomenda))
    }

    @Operation(summary = "Busca encomendas por código", description = "Retorna encomendas que correspondem ao código informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Registros encontrados"),
        ApiResponse(responseCode = "404", description = "Nenhum registro encontrado")
    )
    @GetMapping("/busca/{codigo}")
    fun buscarPorCodigo(
        @PathVariable("codigo") codigo: String
    ): ResponseEntity<List<EncomendaDTOResponse>> {

        val resultado = service.buscaPorCodigo(codigo)

        if (resultado.isEmpty()) {
            return ResponseEntity.notFound().build()
        }

        val resposta = resultado.map {
            mapper.toResponse(it)
        }

        return ResponseEntity.ok(resposta)
    }

    @Operation(summary = "Cadastra nova encomenda", description = "Cria uma encomenda a partir dos dados enviados.")
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Encomenda cadastrada"),
        ApiResponse(responseCode = "400", description = "Dados inválidos (campos obrigatórios ou formato)"),
        ApiResponse(responseCode = "500", description = "Erro interno ao salvar")
    )
    @PostMapping
    fun cadastrar(@Valid @RequestBody encomendaDto: EncomendaDTORequest): ResponseEntity<String> {
        return try {
            service.cadastrar(mapper.toModel(encomendaDto))
            ResponseEntity.status(201).body("Encomenda salva com sucesso")
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao salvar a encomenda")
        }
    }

    @Operation(summary = "Atualiza encomenda", description = "Atualiza os dados da encomenda com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Encomenda atualizada"),
        ApiResponse(responseCode = "400", description = "Dados inválidos"),
        ApiResponse(responseCode = "404", description = "Encomenda não encontrada"),
        ApiResponse(responseCode = "500", description = "Erro interno ao atualizar")
    )
    @PutMapping("/{id}")
    fun atualizar(
        @PathVariable("id") id: Long,
        @Valid @RequestBody encomendaDto: EncomendaDTORequest
    ): ResponseEntity<String> {
        return try {
            if (service.atualizar(id, mapper.toModel(encomendaDto))) {
                ResponseEntity.ok("Encomenda atualizada com sucesso")
            } else {
                ResponseEntity.status(404).body("Encomenda com id: $id não foi encontrada")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao atualizar a encomenda")
        }
    }

    @Operation(summary = "Remove encomenda", description = "Remove a encomenda com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Encomenda removida"),
        ApiResponse(responseCode = "404", description = "Encomenda não encontrada"),
        ApiResponse(responseCode = "500", description = "Erro interno ao remover")
    )
    @DeleteMapping("/{id}")
    fun apagar(@PathVariable("id") id: Long): ResponseEntity<String> {
        return try {
            if (service.apagar(id)) {
                ResponseEntity.ok("Encomenda removida com sucesso")
            } else {
                ResponseEntity.status(404).body("Encomenda com id: $id não foi encontrada")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao remover a encomenda")
        }
    }
}
