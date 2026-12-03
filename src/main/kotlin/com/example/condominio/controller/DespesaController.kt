package com.example.condominio.controller

import org.springframework.web.server.ResponseStatusException
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import com.example.condominio.dto.DespesaDTORequest
import com.example.condominio.dto.DespesaDTOResponse
import com.example.condominio.mapper.DespesaMapper
import com.example.condominio.service.DespesaService
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@Tag(name = "Despesas", description = "Despesas do condomínio")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses(
    ApiResponse(responseCode = "403", description = "Sem token JWT válido ou papel do usuário sem permissão para este endpoint")
)
@RequestMapping("/api/despesas")
class DespesaController(
    private val service: DespesaService,
    private val mapper: DespesaMapper
) {

    @Operation(summary = "Lista despesas", description = "Retorna todos os registros de despesas.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Lista de despesas")
    )
    @GetMapping
    fun lerTodos(): List<DespesaDTOResponse> {
        return service.lerTodos().map { mapper.toResponse(it) }
    }

    @Operation(summary = "Busca despesa por id", description = "Retorna a despesa com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Despesa encontrada"),
        ApiResponse(responseCode = "404", description = "Despesa não encontrada")
    )
    @GetMapping("/{id}")
    fun lerPorId(@PathVariable("id") id: Long): ResponseEntity<DespesaDTOResponse> {
        val despesa = service.lerPorId(id)
            ?: return ResponseEntity.status(404).build()
        return ResponseEntity.ok(mapper.toResponse(despesa))
    }

    @Operation(summary = "Cadastra nova despesa", description = "Cria uma despesa a partir dos dados enviados.")
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Despesa cadastrada"),
        ApiResponse(responseCode = "400", description = "Dados inválidos (campos obrigatórios ou formato)"),
        ApiResponse(responseCode = "500", description = "Erro interno ao salvar")
    )
    @PostMapping
    fun cadastrar(@Valid @RequestBody despesaDto: DespesaDTORequest): ResponseEntity<String> {
        return try {
            service.cadastrar(mapper.toModel(despesaDto))
            ResponseEntity.status(201).body("Despesa salva com sucesso")
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao salvar a despesa")
        }
    }

    @Operation(summary = "Atualiza despesa", description = "Atualiza os dados da despesa com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Despesa atualizada"),
        ApiResponse(responseCode = "400", description = "Dados inválidos"),
        ApiResponse(responseCode = "404", description = "Despesa não encontrada"),
        ApiResponse(responseCode = "500", description = "Erro interno ao atualizar")
    )
    @PutMapping("/{id}")
    fun atualizar(
        @PathVariable("id") id: Long,
        @Valid @RequestBody despesaDto: DespesaDTORequest
    ): ResponseEntity<String> {
        return try {
            if (service.atualizar(id, mapper.toModel(despesaDto))) {
                ResponseEntity.status(200).body("Despesa atualizada com sucesso")
            } else {
                ResponseEntity.status(404).body("Despesa com id: $id não foi encontrada")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao atualizar a despesa")
        }
    }

    @Operation(summary = "Remove despesa", description = "Remove a despesa com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Despesa removida"),
        ApiResponse(responseCode = "404", description = "Despesa não encontrada"),
        ApiResponse(responseCode = "500", description = "Erro interno ao remover")
    )
    @DeleteMapping("/{id}")
    fun apagar(@PathVariable("id") id: Long): ResponseEntity<String> {
        return try {
            if (service.apagar(id)) {
                ResponseEntity.status(200).body("Despesa removida com sucesso")
            } else {
                ResponseEntity.status(404).body("Despesa com id: $id não foi encontrada")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao remover a despesa")
        }
    }

    @Operation(summary = "Busca despesas por categoria", description = "Retorna despesas que correspondem ao categoria informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Registros encontrados"),
        ApiResponse(responseCode = "404", description = "Nenhum registro encontrado")
    )
    @GetMapping("/busca/{categoria}")
    fun buscarPorCategoria(
        @PathVariable("categoria") categoria: String
    ): ResponseEntity<List<DespesaDTOResponse>> {

        val resultado = service.buscarPorCategoria(categoria)

        if (resultado.isEmpty()) {
            return ResponseEntity.notFound().build()
        }

        val resposta = resultado.map {
            mapper.toResponse(it)
        }

        return ResponseEntity.ok(resposta)
    }
}