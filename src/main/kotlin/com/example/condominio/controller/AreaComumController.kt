package com.example.condominio.controller

import org.springframework.web.server.ResponseStatusException
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import com.example.condominio.dto.AreaComumDTORequest
import com.example.condominio.dto.AreaComumDTOResponse
import com.example.condominio.mapper.AreaComumMapper
import com.example.condominio.model.AreaComum
import com.example.condominio.model.TipoDonoImagem
import com.example.condominio.service.FotoCadastroService
import com.example.condominio.service.AreaComumService
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@Tag(name = "Áreas comuns", description = "Gerenciamento das áreas comuns (salão, churrasqueira, piscina...)")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses(
    ApiResponse(responseCode = "403", description = "Sem token JWT válido ou papel do usuário sem permissão para este endpoint")
)
@RequestMapping("/api/areascomuns")
class AreaComumController(
    private val service: AreaComumService,
    private val mapper: AreaComumMapper,
    private val fotos: FotoCadastroService
) {

    private fun respostas(itens: List<AreaComum>): List<AreaComumDTOResponse> {
        val versoes = fotos.versoes(TipoDonoImagem.AREA_COMUM, itens.map { it.id })
        return itens.map { mapper.toResponse(it, versoes[it.id]) }
    }

    @Operation(summary = "Lista áreas comuns", description = "Retorna todos os registros de áreas comuns.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Lista de áreas comuns")
    )
    @GetMapping
    fun lerTodos(): List<AreaComumDTOResponse> {
        return respostas(service.lerTodos())
    }

    @Operation(summary = "Busca área comum por id", description = "Retorna a área comum com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Área comum encontrada"),
        ApiResponse(responseCode = "404", description = "Área comum não encontrada")
    )
    @GetMapping("/{id}")
    fun lerPorId(@PathVariable("id") id: Long): ResponseEntity<AreaComumDTOResponse> {
        val areaComum = service.lerPorId(id)
            ?: return ResponseEntity.status(404).build()
        return ResponseEntity.ok(respostas(listOf(areaComum)).single())
    }

    @Operation(summary = "Cadastra nova área comum", description = "Cria uma área comum a partir dos dados enviados.")
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Área comum cadastrada"),
        ApiResponse(responseCode = "400", description = "Dados inválidos (campos obrigatórios ou formato)"),
        ApiResponse(responseCode = "500", description = "Erro interno ao salvar")
    )
    @PostMapping
    fun cadastrar(@Valid @RequestBody areaComumDto: AreaComumDTORequest): ResponseEntity<String> {
        return try {
            service.cadastrar(mapper.toModel(areaComumDto))
            ResponseEntity.status(201).body("Área comum salva com sucesso")
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao salvar a área comum")
        }
    }

    @Operation(summary = "Atualiza área comum", description = "Atualiza os dados da área comum com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Área comum atualizada"),
        ApiResponse(responseCode = "400", description = "Dados inválidos"),
        ApiResponse(responseCode = "404", description = "Área comum não encontrada"),
        ApiResponse(responseCode = "500", description = "Erro interno ao atualizar")
    )
    @PutMapping("/{id}")
    fun atualizar(
        @PathVariable("id") id: Long,
        @Valid @RequestBody areaComumDto: AreaComumDTORequest
    ): ResponseEntity<String> {
        return try {
            if (service.atualizar(id, mapper.toModel(areaComumDto))) {
                ResponseEntity.status(200).body("Área comum atualizada com sucesso")
            } else {
                ResponseEntity.status(404).body("Área comum com id: $id não foi encontrada")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao atualizar a área comum")
        }
    }

    @Operation(summary = "Remove área comum", description = "Remove a área comum com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Área comum removida"),
        ApiResponse(responseCode = "404", description = "Área comum não encontrada"),
        ApiResponse(responseCode = "500", description = "Erro interno ao remover")
    )
    @DeleteMapping("/{id}")
    fun apagar(@PathVariable("id") id: Long): ResponseEntity<String> {
        return try {
            if (service.apagar(id)) {
                ResponseEntity.status(200).body("Área comum removida com sucesso")
            } else {
                ResponseEntity.status(404).body("Área comum com id: $id não foi encontrada")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao remover a área comum")
        }
    }

    @Operation(summary = "Busca áreas comuns por nome", description = "Retorna áreas comuns que correspondem ao nome informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Registros encontrados"),
        ApiResponse(responseCode = "404", description = "Nenhum registro encontrado")
    )
    @GetMapping("/busca/{nome}")
    fun buscarPorNome(
        @PathVariable("nome") nome: String
    ): ResponseEntity<List<AreaComumDTOResponse>> {

        val resultado = service.buscarPorNome(nome)

        if (resultado.isEmpty()) {
            return ResponseEntity.notFound().build()
        }

        return ResponseEntity.ok(respostas(resultado))
    }
}