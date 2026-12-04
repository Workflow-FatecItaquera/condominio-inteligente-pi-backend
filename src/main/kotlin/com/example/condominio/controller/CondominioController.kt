package com.example.condominio.controller

import com.example.condominio.dto.CondominioDTORequest
import com.example.condominio.dto.CondominioDTOResponse
import com.example.condominio.dto.PessoaDoCondominioDTORequest
import com.example.condominio.mapper.CondominioMapper
import com.example.condominio.model.Condominio
import com.example.condominio.model.TipoDonoImagem
import com.example.condominio.service.CondominioService
import com.example.condominio.service.FotoCadastroService
import com.example.condominio.service.MembroService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.server.ResponseStatusException

@RestController
@Tag(name = "Condomínios", description = "Cadastro dos condomínios")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses(
    ApiResponse(responseCode = "403", description = "Sem token JWT válido ou papel do usuário sem permissão para este endpoint")
)
@RequestMapping("/api/condominios")
class CondominioController(
    private val service: CondominioService,
    private val mapper: CondominioMapper,
    private val fotos: FotoCadastroService,
    private val membros: MembroService
) {

    private fun respostas(itens: List<Condominio>): List<CondominioDTOResponse> {
        val versoes = fotos.versoes(TipoDonoImagem.CONDOMINIO, itens.map { it.id })
        return itens.map { mapper.toResponse(it, versoes[it.id]) }
    }

    @Operation(summary = "Lista condomínios", description = "Retorna todos os registros de condomínios.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Lista de condomínios")
    )
    @GetMapping
    fun lerTodos(): List<CondominioDTOResponse> {
        return respostas(service.lerTodos())
    }

    @Operation(summary = "Busca condomínio por id", description = "Retorna o condomínio com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Condomínio encontrado"),
        ApiResponse(responseCode = "404", description = "Condomínio não encontrado")
    )
    @GetMapping("/{id}")
    fun lerPorId(@PathVariable("id") id: Long): ResponseEntity<CondominioDTOResponse> {
        val condominio = service.lerPorId(id)
            ?: return ResponseEntity.status(404).build()
        return ResponseEntity.ok(respostas(listOf(condominio)).single())
    }

    @Operation(summary = "Busca condomínios por nome", description = "Retorna condomínios que correspondem ao nome informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Registros encontrados"),
        ApiResponse(responseCode = "404", description = "Nenhum registro encontrado")
    )
    @GetMapping("/busca/{nome}")
    fun lerPorNome(@PathVariable("nome") nome: String): ResponseEntity<List<CondominioDTOResponse>> {
        val condominios = service.lerPorNome(nome)
        if (condominios.isEmpty()) {
            return ResponseEntity.status(404).build()
        }
        return ResponseEntity.ok(respostas(condominios))
    }

    @Operation(summary = "Cadastra novo condomínio", description = "Cria um condomínio a partir dos dados enviados.")
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Condomínio cadastrado"),
        ApiResponse(responseCode = "400", description = "Dados inválidos (campos obrigatórios ou formato)"),
        ApiResponse(responseCode = "500", description = "Erro interno ao salvar")
    )
    @PostMapping
    fun cadastrar(@Valid @RequestBody condominioDto: CondominioDTORequest): ResponseEntity<String> {
        return try {
            service.cadastrar(mapper.toModel(condominioDto))
            ResponseEntity.status(201).body("Condomínio salvo com sucesso")
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao salvar o condomínio")
        }
    }

    @Operation(summary = "Cadastra um morador ou porteiro já com acesso ao condomínio (síndico)")
    @PostMapping("/{cid}/usuarios")
    fun cadastrarPessoa(
        @PathVariable("cid") cid: Long, @Valid @RequestBody dados: PessoaDoCondominioDTORequest
    ): ResponseEntity<Map<String, Long>> =
        ResponseEntity.status(201).body(mapOf("id" to membros.cadastrarPessoa(cid, dados)))

    @Operation(summary = "Atualiza condomínio", description = "Atualiza os dados do condomínio com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Condomínio atualizado"),
        ApiResponse(responseCode = "400", description = "Dados inválidos"),
        ApiResponse(responseCode = "404", description = "Condomínio não encontrado"),
        ApiResponse(responseCode = "500", description = "Erro interno ao atualizar")
    )
    @PutMapping("/{id}")
    fun atualizar(
        @PathVariable("id") id: Long,
        @Valid @RequestBody condominioDto: CondominioDTORequest
    ): ResponseEntity<String> {
        return try {
            if (service.atualizar(id, mapper.toModel(condominioDto))) {
                ResponseEntity.status(200).body("Condomínio atualizado com sucesso")
            } else {
                ResponseEntity.status(404).body("Condomínio com id: $id não foi encontrado")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao atualizar o condomínio")
        }
    }

    @Operation(summary = "Remove condomínio", description = "Remove o condomínio com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Condomínio removido"),
        ApiResponse(responseCode = "404", description = "Condomínio não encontrado"),
        ApiResponse(responseCode = "500", description = "Erro interno ao remover")
    )
    @DeleteMapping("/{id}")
    fun apagar(@PathVariable("id") id: Long): ResponseEntity<String> {
        return try {
            if (service.apagar(id)) {
                ResponseEntity.status(200).body("Condomínio removido com sucesso")
            } else {
                ResponseEntity.status(404).body("Condomínio com id: $id não foi encontrado")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao remover o condomínio")
        }
    }
}