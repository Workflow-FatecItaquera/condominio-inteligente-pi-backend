package com.example.condominio.controller

import com.example.condominio.dto.CredenciaisDTO
import com.example.condominio.dto.UsuarioCadastroDTO
import com.example.condominio.model.Usuario
import com.example.condominio.security.JwtUtils
import com.example.condominio.security.Papeis
import com.example.condominio.security.UserDetailImplementation
import com.example.condominio.security.conflito
import com.example.condominio.service.UsuarioService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.ExampleObject
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.BadCredentialsException
import org.springframework.security.authentication.DisabledException
import org.springframework.security.authentication.InternalAuthenticationServiceException
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.transaction.TransactionException
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@RestController
@Tag(name = "Autenticação", description = "Login e cadastro de contas. Endpoints públicos (não exigem token).")
@RequestMapping("/auth")
class AuthController(
    private val service: UsuarioService,
    private val jwt: JwtUtils,
    private val authenticationManager: AuthenticationManager
) {

    private val log = LoggerFactory.getLogger(javaClass)

    @Operation(
        summary = "Autentica o usuário e gera o token JWT",
        description = "Recebe e-mail e senha e devolve o token JWT (texto puro). " +
            "Use o token no botão **Authorize** do Swagger UI para chamar os demais endpoints."
    )
    @ApiResponses(
        ApiResponse(
            responseCode = "200",
            description = "Autenticado com sucesso; o corpo é o token JWT",
            content = [Content(mediaType = "application/json", schema = Schema(type = "string"),
                examples = [ExampleObject(value = "eyJhbGciOiJIUzI1NiJ9...")])]
        ),
        ApiResponse(responseCode = "400", description = "E-mail ou senha não informados"),
        ApiResponse(
            responseCode = "401",
            description = "E-mail não cadastrado, senha incorreta ou conta desativada",
            content = [Content(mediaType = "application/json",
                examples = [ExampleObject(value = "{\"mensagem\":\"A senha está incorreta.\"}")])]
        ),
        ApiResponse(responseCode = "503", description = "Banco de dados indisponível")
    )
    @PostMapping("/login", "/signin")
    fun login(@Valid @RequestBody credenciaisDTO: CredenciaisDTO): ResponseEntity<String> {
        val email = credenciaisDTO.email.trim()
        val userDetails = autenticar(email, credenciaisDTO.senha).principal as UserDetailImplementation
        val id = requireNotNull(userDetails.usuario.id)

        // O frontend exige um perfil no token. Para contas sem vínculo, MORADOR é só indicação de tela:
        // as autoridades são relidas do banco a cada requisição.
        val roles = userDetails.authorities.map { it.authority }.ifEmpty { listOf("ROLE_${Papeis.MORADOR}") }
        val claims = mapOf(
            "roles" to roles,
            "email" to userDetails.username,
            "usuarioId" to id
        )
        // O registro do último acesso é informativo: uma falha nele não impede a entrada.
        runCatching { service.registrarAcesso(id) }.onFailure { log.warn("Último acesso não registrado", it) }
        return ResponseEntity.ok(jwt.generateToken(userDetails.username, claims))
    }

    private fun autenticar(email: String, senha: String): Authentication =
        try {
            authenticationManager.authenticate(UsernamePasswordAuthenticationToken(email, senha))
        } catch (_: DisabledException) {
            throw recusa("Esta conta está desativada.")
        } catch (_: BadCredentialsException) {
            throw recusa(
                if (service.porEmail(email) == null) "Não encontramos uma conta com este e-mail."
                else "A senha está incorreta."
            )
        } catch (e: InternalAuthenticationServiceException) {
            // Falha ao consultar a conta não é credencial errada.
            log.error("Falha interna durante o login", e)
            if (e.cause is DataAccessException || e.cause is TransactionException) {
                throw ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Não foi possível acessar o banco de dados. Tente novamente em instantes."
                )
            }
            throw ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Erro interno ao entrar. Tente novamente.")
        }

    private fun recusa(motivo: String) = ResponseStatusException(HttpStatus.UNAUTHORIZED, motivo)

    @Operation(
        summary = "Cadastra uma nova conta",
        description = "Cria uma conta sem vínculo condominial. Papéis em condomínios vêm de vínculos aprovados."
    )
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Usuário cadastrado com sucesso"),
        ApiResponse(responseCode = "400", description = "Dados inválidos (campos obrigatórios ou formato)"),
        ApiResponse(responseCode = "409", description = "E-mail (ou CPF, quando informado) já cadastrado")
    )
    @PostMapping("/register", "/signup")
    fun register(@Valid @RequestBody usuarioCadastroDTO: UsuarioCadastroDTO): ResponseEntity<String> {
        val cpf = usuarioCadastroDTO.cpf?.ifBlank { null }
        service.motivoDeDuplicidade(usuarioCadastroDTO.email, cpf)?.let { throw conflito(it) }
        val usuario = Usuario(
            nome = usuarioCadastroDTO.nome,
            cpf = cpf,
            email = usuarioCadastroDTO.email,
            senha = usuarioCadastroDTO.senha,
            telefone = usuarioCadastroDTO.telefone,
            papeis = Papeis.MORADOR,
            active = true
        )
        if (!service.cadastrar(usuario)) throw conflito("O e-mail ou o CPF informado já está cadastrado.")
        return ResponseEntity.status(HttpStatus.CREATED).body("Usuário cadastrado com sucesso")
    }
}
