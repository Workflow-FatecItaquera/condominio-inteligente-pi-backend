package com.example.condominio.controller

import com.example.condominio.dto.UsuarioCadastroDTO
import com.example.condominio.dto.UsuarioDTORequest
import com.example.condominio.dto.UsuarioDTOResponse
import com.example.condominio.dto.UsuarioPapelDTO
import com.example.condominio.mapper.UsuarioMapper
import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.TipoDonoImagem
import com.example.condominio.model.Usuario
import com.example.condominio.security.Papeis
import com.example.condominio.security.conflito
import com.example.condominio.security.requisicaoInvalida
import com.example.condominio.service.FotoCadastroService
import com.example.condominio.service.MembroService
import com.example.condominio.service.UsuarioService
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
@Tag(name = "Usuários", description = "Gerenciamento de usuários e seus papéis")
@SecurityRequirement(name = "bearerAuth")
@ApiResponses(
    ApiResponse(responseCode = "403", description = "Sem token JWT válido ou papel do usuário sem permissão para este endpoint")
)
@RequestMapping("/api/usuarios")
class UsuarioController(
    private val service: UsuarioService,
    private val mapper: UsuarioMapper,
    private val membros: MembroService,
    private val fotos: FotoCadastroService
) {

    private fun respostas(itens: List<Usuario>): List<UsuarioDTOResponse> {
        val versoes = fotos.versoes(TipoDonoImagem.USUARIO, itens.map { it.id })
        return itens.map { mapper.toResponse(it, versoes[it.id]) }
    }

    @Operation(summary = "Lista usuários", description = "Retorna todos os registros de usuários.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Lista de usuários")
    )
    @GetMapping
    fun lerTodos(): List<UsuarioDTOResponse> {
        return respostas(service.lerTodos())
    }

    @Operation(summary = "Busca usuário por id", description = "Retorna o usuário com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Usuário encontrado"),
        ApiResponse(responseCode = "404", description = "Usuário não encontrado")
    )
    @GetMapping("/{id}")
    fun lerPorId(@PathVariable("id") id: Long): ResponseEntity<UsuarioDTOResponse> {
        val usuario = service.lerPorId(id)
            ?: return ResponseEntity.status(404).build()
        return ResponseEntity.ok(respostas(listOf(usuario)).single())
    }

    @Operation(summary = "Busca usuários por nome", description = "Retorna usuários que correspondem ao nome informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Registros encontrados"),
        ApiResponse(responseCode = "404", description = "Nenhum registro encontrado")
    )
    @GetMapping("/busca/{nome}")
    fun lerPorNome(@PathVariable("nome") nome: String): ResponseEntity<List<UsuarioDTOResponse>> {
        val usuario = service.lerPorNome(nome)

        if (usuario.isEmpty()) {
            return ResponseEntity.status(404).build()
        }

        return ResponseEntity.ok(respostas(usuario))
    }

    @Operation(
        summary = "Cadastra usuário",
        description = "Cria uma conta sem vínculo (síndico). Para criá-la já no condomínio, use " +
            "POST /api/condominios/{cid}/usuarios; o autocadastro continua em /auth/register."
    )
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Usuário cadastrado"),
        ApiResponse(responseCode = "400", description = "Dados inválidos"),
        ApiResponse(responseCode = "409", description = "E-mail ou CPF já cadastrado")
    )
    @PostMapping
    fun cadastrar(@Valid @RequestBody dados: UsuarioCadastroDTO): ResponseEntity<String> {
        val cpf = dados.cpf?.ifBlank { null }
        service.motivoDeDuplicidade(dados.email, cpf)?.let { throw conflito(it) }
        val usuario = Usuario(
            nome = dados.nome, cpf = cpf, email = dados.email, senha = dados.senha,
            telefone = dados.telefone, papeis = Papeis.MORADOR, active = true
        )
        return if (service.cadastrar(usuario)) ResponseEntity.status(201).body("Usuário cadastrado com sucesso")
        else ResponseEntity.status(409).body("E-mail ou CPF já cadastrado")
    }

    @Operation(summary = "Atualiza usuário", description = "Atualiza os dados do usuário com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Usuário atualizado"),
        ApiResponse(responseCode = "400", description = "Dados inválidos"),
        ApiResponse(responseCode = "404", description = "Usuário não encontrado"),
        ApiResponse(responseCode = "500", description = "Erro interno ao atualizar")
    )
    @PutMapping("/{id}")
    fun atualizar(
        @PathVariable("id") id: Long,
        @Valid @RequestBody usuarioDto: UsuarioDTORequest
    ): ResponseEntity<String> {
        return try {
            if (service.atualizar(id, mapper.toModel(usuarioDto))) {
                ResponseEntity.status(200).body("Usuário atualizado com sucesso")
            } else {
                ResponseEntity.status(404).body("Usuário com id: $id não foi encontrado")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao atualizar o usuário")
        }
    }

    @Operation(summary = "Altera o papel de um membro", description = "O síndico define MORADOR, PORTARIA ou SINDICO no próprio condomínio.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Papel alterado"),
        ApiResponse(responseCode = "400", description = "Papel inválido"),
        ApiResponse(responseCode = "404", description = "Usuário não encontrado")
    )
    @PutMapping("/{id}/papeis")
    fun alterarPapel(
        @PathVariable("id") id: Long,
        @Valid @RequestBody papelDto: UsuarioPapelDTO
    ): ResponseEntity<String> {
        return try {
            if (aplicarPapel(id, papelDto)) {
                ResponseEntity.status(200).body("Papel do usuário alterado com sucesso")
            } else {
                ResponseEntity.status(404).body("Usuário com id: $id não foi encontrado")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao alterar o papel do usuário")
        }
    }

    @Operation(summary = "Remove usuário", description = "Remove o usuário com o id informado.")
    @ApiResponses(
        ApiResponse(responseCode = "200", description = "Usuário removido"),
        ApiResponse(responseCode = "404", description = "Usuário não encontrado"),
        ApiResponse(responseCode = "500", description = "Erro interno ao remover")
    )
    @DeleteMapping("/{id}")
    fun apagar(@PathVariable("id") id: Long): ResponseEntity<String> {
        return try {
            if (service.apagar(id)) {
                ResponseEntity.status(200).body("Usuário removido com sucesso")
            } else {
                ResponseEntity.status(404).body("Usuário com id: $id não foi encontrado")
            }
        } catch (e: ResponseStatusException) {
            throw e
        } catch (_: Exception) {
            ResponseEntity.status(500).body("Erro ao remover o usuário")
        }
    }

    private fun aplicarPapel(id: Long, dados: UsuarioPapelDTO): Boolean {
        val condominioId = dados.condominioId ?: throw requisicaoInvalida("Informe o condomínio")
        membros.definirPapel(id, condominioId, PapelCondominio.valueOf(dados.papel))
        return true
    }
}
