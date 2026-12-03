package com.example.condominio.controller

import org.springframework.web.server.ResponseStatusException
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import com.example.condominio.dto.PagamentoRegistradoDTORequest
import com.example.condominio.dto.PagamentoRegistradoDTOResponse
import com.example.condominio.mapper.PagamentoRegistradoMapper
import com.example.condominio.service.PagamentoRegistradoService
import jakarta.validation.Valid
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@Tag(name = "Pagamentos", description = "Pagamentos registrados das cobranças")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses(
    ApiResponse(responseCode = "403", description = "Sem token JWT válido ou papel do usuário sem permissão para este endpoint")
)
@RequestMapping("/api/pagamentos")
class PagamentoRegistradoController(
    private val service: PagamentoRegistradoService,
    private val mapper: PagamentoRegistradoMapper
) {

    @Operation(summary = "Lista pagamentos", description = "Retorna todos os registros de pagamentos.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Lista de pagamentos")
    )
    @GetMapping
    fun lerTodos(): List<PagamentoRegistradoDTOResponse> {
        return service.lerTodos().map { mapper.toResponse(it) }
    }

    @Operation(summary = "Busca pagamento por id", description = "Retorna o pagamento com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Pagamento encontrado"),
        ApiResponse(responseCode = "404", description = "Pagamento não encontrado")
    )
    @GetMapping("/{id}")
    fun lerPorId(@PathVariable("id") id: Long): ResponseEntity<PagamentoRegistradoDTOResponse> {
        val pagamento = service.lerPorId(id)
            ?: return ResponseEntity.status(404).build()
        return ResponseEntity.ok(mapper.toResponse(pagamento))
    }

    @Operation(summary = "Cadastra novo pagamento", description = "Cria um pagamento a partir dos dados enviados.")
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Pagamento cadastrado"),
        ApiResponse(responseCode = "400", description = "Dados inválidos (campos obrigatórios ou formato)"),
        ApiResponse(responseCode = "500", description = "Erro interno ao salvar")
    )
    @PostMapping
    fun cadastrar(@Valid @RequestBody pagamentoDto: PagamentoRegistradoDTORequest): ResponseEntity<String> {
        return try {
            service.cadastrar(mapper.toModel(pagamentoDto))
            ResponseEntity.status(201).body("Pagamento salvo com sucesso")
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao salvar o pagamento")
        }
    }

    @Operation(summary = "Atualiza pagamento", description = "Atualiza os dados do pagamento com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Pagamento atualizado"),
        ApiResponse(responseCode = "400", description = "Dados inválidos"),
        ApiResponse(responseCode = "404", description = "Pagamento não encontrado"),
        ApiResponse(responseCode = "500", description = "Erro interno ao atualizar")
    )
    @PutMapping("/{id}")
    fun atualizar(
        @PathVariable("id") id: Long,
        @Valid @RequestBody pagamentoDto: PagamentoRegistradoDTORequest
    ): ResponseEntity<String> {
        return try {
            if (service.atualizar(id, mapper.toModel(pagamentoDto))) {
                ResponseEntity.status(200).body("Pagamento atualizado com sucesso")
            } else {
                ResponseEntity.status(404).body("Pagamento com id: $id não foi encontrado")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao atualizar o pagamento")
        }
    }

    @Operation(summary = "Remove pagamento", description = "Remove o pagamento com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Pagamento removido"),
        ApiResponse(responseCode = "404", description = "Pagamento não encontrado"),
        ApiResponse(responseCode = "500", description = "Erro interno ao remover")
    )
    @DeleteMapping("/{id}")
    fun apagar(@PathVariable("id") id: Long): ResponseEntity<String> {
        return try {
            if (service.apagar(id)) {
                ResponseEntity.status(200).body("Pagamento removido com sucesso")
            } else {
                ResponseEntity.status(404).body("Pagamento com id: $id não foi encontrado")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao remover o pagamento")
        }
    }

    @Operation(summary = "Busca pagamentos por forma de pagamento", description = "Retorna pagamentos que correspondem ao forma de pagamento informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Registros encontrados"),
        ApiResponse(responseCode = "404", description = "Nenhum registro encontrado")
    )
    @GetMapping("/busca/{formaPagamento}")
    fun buscarPorFormaPagamento(
        @PathVariable("formaPagamento") formaPagamento: String
    ): ResponseEntity<List<PagamentoRegistradoDTOResponse>> {

        val resultado = service.buscarPorFormaPagamento(formaPagamento)

        if (resultado.isEmpty()) {
            return ResponseEntity.notFound().build()
        }

        val resposta = resultado.map {
            mapper.toResponse(it)
        }

        return ResponseEntity.ok(resposta)
    }
}