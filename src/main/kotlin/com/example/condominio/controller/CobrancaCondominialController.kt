package com.example.condominio.controller

import org.springframework.web.server.ResponseStatusException
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import com.example.condominio.dto.CobrancaCondominialDTORequest
import com.example.condominio.dto.CobrancaCondominialDTOResponse
import com.example.condominio.mapper.CobrancaCondominialMapper
import com.example.condominio.service.CobrancaCondominialService
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@Tag(name = "Cobranças", description = "Cobranças condominiais emitidas para os apartamentos")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses(
    ApiResponse(responseCode = "403", description = "Sem token JWT válido ou papel do usuário sem permissão para este endpoint")
)
@RequestMapping("/api/cobrancas")
class CobrancaCondominialController(
    private val service: CobrancaCondominialService,
    private val mapper: CobrancaCondominialMapper
) {

    @Operation(summary = "Lista cobranças", description = "Retorna todos os registros de cobranças.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Lista de cobranças")
    )
    @GetMapping
    fun lerTodos(): List<CobrancaCondominialDTOResponse> {
        return service.lerTodos().map { mapper.toResponse(it) }
    }

    @Operation(summary = "Busca cobrança por id", description = "Retorna a cobrança com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Cobrança encontrada"),
        ApiResponse(responseCode = "404", description = "Cobrança não encontrada")
    )
    @GetMapping("/{id}")
    fun lerPorId(@PathVariable("id") id: Long): ResponseEntity<CobrancaCondominialDTOResponse> {
        val cobranca = service.lerPorId(id)
            ?: return ResponseEntity.status(404).build()
        return ResponseEntity.ok(mapper.toResponse(cobranca))
    }

    @Operation(summary = "Cadastra nova cobrança", description = "Cria uma cobrança a partir dos dados enviados.")
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Cobrança cadastrada"),
        ApiResponse(responseCode = "400", description = "Dados inválidos (campos obrigatórios ou formato)"),
        ApiResponse(responseCode = "500", description = "Erro interno ao salvar")
    )
    @PostMapping
    fun cadastrar(@Valid @RequestBody cobrancaDto: CobrancaCondominialDTORequest): ResponseEntity<String> {
        return try {
            service.cadastrar(mapper.toModel(cobrancaDto))
            ResponseEntity.status(201).body("Cobrança salva com sucesso")
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao salvar a cobrança")
        }
    }

    @Operation(summary = "Atualiza cobrança", description = "Atualiza os dados da cobrança com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Cobrança atualizada"),
        ApiResponse(responseCode = "400", description = "Dados inválidos"),
        ApiResponse(responseCode = "404", description = "Cobrança não encontrada"),
        ApiResponse(responseCode = "500", description = "Erro interno ao atualizar")
    )
    @PutMapping("/{id}")
    fun atualizar(
        @PathVariable("id") id: Long,
        @Valid @RequestBody cobrancaDto: CobrancaCondominialDTORequest
    ): ResponseEntity<String> {
        return try {
            if (service.atualizar(id, mapper.toModel(cobrancaDto))) {
                ResponseEntity.status(200).body("Cobrança atualizada com sucesso")
            } else {
                ResponseEntity.status(404).body("Cobrança com id: $id não foi encontrada")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao atualizar a cobrança")
        }
    }

    @Operation(summary = "Remove cobrança", description = "Remove a cobrança com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Cobrança removida"),
        ApiResponse(responseCode = "404", description = "Cobrança não encontrada"),
        ApiResponse(responseCode = "500", description = "Erro interno ao remover")
    )
    @DeleteMapping("/{id}")
    fun apagar(@PathVariable("id") id: Long): ResponseEntity<String> {
        return try {
            if (service.apagar(id)) {
                ResponseEntity.status(200).body("Cobrança removida com sucesso")
            } else {
                ResponseEntity.status(404).body("Cobrança com id: $id não foi encontrada")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao remover a cobrança")
        }
    }

    @Operation(summary = "Busca cobranças por descrição", description = "Retorna cobranças que correspondem ao descrição informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Registros encontrados"),
        ApiResponse(responseCode = "404", description = "Nenhum registro encontrado")
    )
    @GetMapping("/busca/{descricao}")
    fun buscarPorDescricao(
        @PathVariable("descricao") descricao: String
    ): ResponseEntity<List<CobrancaCondominialDTOResponse>> {

        val resultado = service.buscarPorDescricao(descricao)

        if (resultado.isEmpty()) {
            return ResponseEntity.notFound().build()
        }

        val resposta = resultado.map {
            mapper.toResponse(it)
        }

        return ResponseEntity.ok(resposta)
    }
}