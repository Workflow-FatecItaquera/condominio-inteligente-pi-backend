package com.example.condominio.controller

import org.springframework.web.server.ResponseStatusException
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import com.example.condominio.dto.ApartamentoDTORequest
import com.example.condominio.dto.ApartamentoDTOResponse
import com.example.condominio.dto.CondominioDTOResponse
import com.example.condominio.mapper.ApartamentoMapper
import com.example.condominio.service.ApartamentoService
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@Tag(name = "Apartamentos", description = "Cadastro e consulta de apartamentos do condomínio")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses(
    ApiResponse(responseCode = "403", description = "Sem token JWT válido ou papel do usuário sem permissão para este endpoint")
)
@RequestMapping("/api/apartamentos")
class ApartamentoController(
    private val service: ApartamentoService,
    private val mapper: ApartamentoMapper
) {

    @Operation(summary = "Lista apartamentos", description = "Retorna todos os registros de apartamentos.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Lista de apartamentos")
    )
    @GetMapping
    fun lerTodos(): List<ApartamentoDTOResponse> {
        return service.lerTodos().map { mapper.toResponse(it) }
    }

    @Operation(summary = "Busca apartamento por id", description = "Retorna o apartamento com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Apartamento encontrado"),
        ApiResponse(responseCode = "404", description = "Apartamento não encontrado")
    )
    @GetMapping("/{id}")
    fun lerPorId(@PathVariable("id") id: Long): ResponseEntity<ApartamentoDTOResponse> {
        val apartamento = service.lerPorId(id)
            ?: return ResponseEntity.status(404).build()
        return ResponseEntity.ok(mapper.toResponse(apartamento))
    }

    @Operation(summary = "Busca apartamentos por bloco", description = "Retorna apartamentos que correspondem ao bloco informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Registros encontrados"),
        ApiResponse(responseCode = "404", description = "Nenhum registro encontrado")
    )
    @GetMapping("/busca/{bloco}")
    fun lerPorBloco(@PathVariable("bloco") bloco: String): ResponseEntity<List<ApartamentoDTOResponse>> {
        val apartamento = service.lerPorBloco(bloco)
        if (apartamento.isEmpty()) {
            return ResponseEntity.status(404).build()
        }
        val resposta = apartamento.map { mapper.toResponse(it) }
        return ResponseEntity.ok(resposta)
    }

    @Operation(summary = "Cadastra novo apartamento", description = "Cria um apartamento a partir dos dados enviados.")
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Apartamento cadastrado"),
        ApiResponse(responseCode = "400", description = "Dados inválidos (campos obrigatórios ou formato)"),
        ApiResponse(responseCode = "500", description = "Erro interno ao salvar")
    )
    @PostMapping
    fun cadastrar(@Valid @RequestBody apartamentoDto: ApartamentoDTORequest): ResponseEntity<String> {
        return try {
            service.cadastrar(mapper.toModel(apartamentoDto))
            ResponseEntity.status(201).body("Apartamento salvo com sucesso")
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao salvar o apartamento")
        }
    }

    @Operation(summary = "Atualiza apartamento", description = "Atualiza os dados do apartamento com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Apartamento atualizado"),
        ApiResponse(responseCode = "400", description = "Dados inválidos"),
        ApiResponse(responseCode = "404", description = "Apartamento não encontrado"),
        ApiResponse(responseCode = "500", description = "Erro interno ao atualizar")
    )
    @PutMapping("/{id}")
    fun atualizar(
        @PathVariable("id") id: Long,
        @Valid @RequestBody apartamentoDto: ApartamentoDTORequest
    ): ResponseEntity<String> {
        return try {
            if (service.atualizar(id, mapper.toModel(apartamentoDto))) {
                ResponseEntity.status(200).body("Apartamento atualizado com sucesso")
            } else {
                ResponseEntity.status(404).body("Apartamento com id: $id não foi encontrado")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao atualizar o apartamento")
        }
    }

    @Operation(summary = "Remove apartamento", description = "Remove o apartamento com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Apartamento removido"),
        ApiResponse(responseCode = "404", description = "Apartamento não encontrado"),
        ApiResponse(responseCode = "500", description = "Erro interno ao remover")
    )
    @DeleteMapping("/{id}")
    fun apagar(@PathVariable("id") id: Long): ResponseEntity<String> {
        return try {
            if (service.apagar(id)) {
                ResponseEntity.status(200).body("Apartamento removido com sucesso")
            } else {
                ResponseEntity.status(404).body("Apartamento com id: $id não foi encontrado")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao remover o apartamento")
        }
    }
}