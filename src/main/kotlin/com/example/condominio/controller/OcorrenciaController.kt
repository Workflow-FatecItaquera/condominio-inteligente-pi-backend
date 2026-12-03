package com.example.condominio.controller

import org.springframework.web.server.ResponseStatusException
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import com.example.condominio.dto.OcorrenciaDTORequest
import com.example.condominio.dto.OcorrenciaDTOResponse
import com.example.condominio.mapper.OcorrenciaMapper
import com.example.condominio.model.Ocorrencia
import com.example.condominio.service.OcorrenciaService
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@Tag(name = "Ocorrências", description = "Registro e acompanhamento de ocorrências")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses(
    ApiResponse(responseCode = "403", description = "Sem token JWT válido ou papel do usuário sem permissão para este endpoint")
)
@RequestMapping("/api/ocorrencias")
class OcorrenciaController(
    private val service: OcorrenciaService,
    private val mapper: OcorrenciaMapper
) {

    private fun resposta(ocorrencia: Ocorrencia) = mapper.toResponse(ocorrencia, service.acesso(ocorrencia))

    @Operation(
        summary = "Lista ocorrências",
        description = "Síndico: todas do condomínio. Morador e portaria: as que registraram e as liberadas pela visibilidade."
    )
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Lista de ocorrências")
    )
    @GetMapping
    fun lerTodos(): List<OcorrenciaDTOResponse> {
        return service.lerTodos().map(::resposta)
    }

    @Operation(summary = "Busca ocorrência por id", description = "Retorna a ocorrência com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Ocorrência encontrada"),
        ApiResponse(responseCode = "404", description = "Ocorrência não encontrada")
    )
    @GetMapping("/{id}")
    fun lerPorId(@PathVariable("id") id: Long): ResponseEntity<OcorrenciaDTOResponse> {
        val ocorrencia = service.lerPorId(id)
            ?: return ResponseEntity.status(404).build()
        return ResponseEntity.ok(resposta(ocorrencia))
    }

    @Operation(summary = "Busca ocorrências por categoria", description = "Retorna ocorrências que correspondem ao categoria informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Registros encontrados"),
        ApiResponse(responseCode = "404", description = "Nenhum registro encontrado")
    )
    @GetMapping("/busca/{categoria}")
    fun buscaPorCategoria(
        @PathVariable("categoria") categoria: String
    ): ResponseEntity<List<OcorrenciaDTOResponse>> {

        val resultado = service.buscaPorCategoria(categoria)

        if (resultado.isEmpty()) {
            return ResponseEntity.notFound().build()
        }

        return ResponseEntity.ok(resultado.map(::resposta))
    }

    @Operation(summary = "Cadastra nova ocorrência", description = "Cria uma ocorrência a partir dos dados enviados.")
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Ocorrência cadastrada"),
        ApiResponse(responseCode = "400", description = "Dados inválidos (campos obrigatórios ou formato)"),
        ApiResponse(responseCode = "500", description = "Erro interno ao salvar")
    )
    @PostMapping
    fun cadastrar(@Valid @RequestBody ocorrenciaDto: OcorrenciaDTORequest): ResponseEntity<String> {
        return try {
            service.cadastrar(mapper.toModel(ocorrenciaDto))
            ResponseEntity.status(201).body("Ocorrência salva com sucesso")
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao salvar a ocorrência")
        }
    }

    @Operation(summary = "Atualiza ocorrência", description = "Atualiza os dados da ocorrência com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Ocorrência atualizada"),
        ApiResponse(responseCode = "400", description = "Dados inválidos"),
        ApiResponse(responseCode = "404", description = "Ocorrência não encontrada"),
        ApiResponse(responseCode = "500", description = "Erro interno ao atualizar")
    )
    @PutMapping("/{id}")
    fun atualizar(
        @PathVariable("id") id: Long,
        @Valid @RequestBody ocorrenciaDto: OcorrenciaDTORequest
    ): ResponseEntity<String> {
        return try {
            if (service.atualizar(id, mapper.toModel(ocorrenciaDto), ocorrenciaDto.visibilidade)) {
                ResponseEntity.ok("Ocorrência atualizada com sucesso")
            } else {
                ResponseEntity.status(404).body("Ocorrência com id: $id não foi encontrada")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao atualizar a ocorrência")
        }
    }

    @Operation(summary = "Remove ocorrência", description = "Remove a ocorrência com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Ocorrência removida"),
        ApiResponse(responseCode = "404", description = "Ocorrência não encontrada"),
        ApiResponse(responseCode = "500", description = "Erro interno ao remover")
    )
    @DeleteMapping("/{id}")
    fun apagar(@PathVariable("id") id: Long): ResponseEntity<String> {
        return try {
            if (service.apagar(id)) {
                ResponseEntity.ok("Ocorrência removida com sucesso")
            } else {
                ResponseEntity.status(404).body("Ocorrência com id: $id não foi encontrada")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao remover a ocorrência")
        }
    }
}
