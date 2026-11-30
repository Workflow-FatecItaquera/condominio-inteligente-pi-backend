package com.example.condominio.controller

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import com.example.condominio.dto.VisitanteDTORequest
import com.example.condominio.dto.VisitanteDTOResponse
import com.example.condominio.mapper.VisitanteMapper
import com.example.condominio.service.VisitanteService
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@Tag(name = "Visitantes", description = "Controle de visitantes")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses(
    ApiResponse(responseCode = "403", description = "Sem token JWT válido ou papel do usuário sem permissão para este endpoint")
)
@RequestMapping("/api/visitantes")
class VisitanteController(
    private val service: VisitanteService,
    private val mapper: VisitanteMapper
) {

    @Operation(summary = "Lista visitantes", description = "Retorna todos os registros de visitantes.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Lista de visitantes")
    )
    @GetMapping
    fun lerTodos(): List<VisitanteDTOResponse> {
        return service.lerTodos().map { mapper.toResponse(it) }
    }

    @Operation(summary = "Busca visitante por id", description = "Retorna o visitante com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Visitante encontrado"),
        ApiResponse(responseCode = "404", description = "Visitante não encontrado")
    )
    @GetMapping("/{id}")
    fun lerPorId(@PathVariable("id") id: Long): ResponseEntity<VisitanteDTOResponse> {
        val visitante = service.lerPorId(id)
            ?: return ResponseEntity.status(404).build()
        return ResponseEntity.ok(mapper.toResponse(visitante))
    }

    @Operation(summary = "Cadastra novo visitante", description = "Cria um visitante a partir dos dados enviados.")
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Visitante cadastrado"),
        ApiResponse(responseCode = "400", description = "Dados inválidos (campos obrigatórios ou formato)"),
        ApiResponse(responseCode = "500", description = "Erro interno ao salvar")
    )
    @PostMapping
    fun cadastrar(@Valid @RequestBody visitanteDto: VisitanteDTORequest): ResponseEntity<String> {
        return try {
            service.cadastrar(mapper.toModel(visitanteDto))
            ResponseEntity.status(201).body("Visitante salvo com sucesso")
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao salvar o visitante")
        }
    }

    @Operation(summary = "Atualiza visitante", description = "Atualiza os dados do visitante com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Visitante atualizado"),
        ApiResponse(responseCode = "400", description = "Dados inválidos"),
        ApiResponse(responseCode = "404", description = "Visitante não encontrado"),
        ApiResponse(responseCode = "500", description = "Erro interno ao atualizar")
    )
    @PutMapping("/{id}")
    fun atualizar(
        @PathVariable("id") id: Long,
        @Valid @RequestBody visitanteDto: VisitanteDTORequest
    ): ResponseEntity<String> {
        return try {
            if (service.atualizar(id, mapper.toModel(visitanteDto))) {
                ResponseEntity.status(200).body("Visitante atualizado com sucesso")
            } else {
                ResponseEntity.status(404).body("Visitante com id: $id não foi encontrado")
            }
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao atualizar o visitante")
        }
    }

    @Operation(summary = "Remove visitante", description = "Remove o visitante com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Visitante removido"),
        ApiResponse(responseCode = "404", description = "Visitante não encontrado"),
        ApiResponse(responseCode = "500", description = "Erro interno ao remover")
    )
    @DeleteMapping("/{id}")
    fun apagar(@PathVariable("id") id: Long): ResponseEntity<String> {
        return try {
            if (service.apagar(id)) {
                ResponseEntity.status(200).body("Visitante removido com sucesso")
            } else {
                ResponseEntity.status(404).body("Visitante com id: $id não foi encontrado")
            }
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao remover o visitante")
        }
    }

    @Operation(summary = "Busca visitantes por nome", description = "Retorna visitantes que correspondem ao nome informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Registros encontrados"),
        ApiResponse(responseCode = "404", description = "Nenhum registro encontrado")
    )
    @GetMapping("/busca/{nome}")
    fun buscarPorNome(
        @PathVariable("nome") nome: String
    ): ResponseEntity<List<VisitanteDTOResponse>> {

        val resultado = service.buscarPorNome(nome)

        if (resultado.isEmpty()) {
            return ResponseEntity.notFound().build()
        }

        val resposta = resultado.map {
            mapper.toResponse(it)
        }

        return ResponseEntity.ok(resposta)
    }
}