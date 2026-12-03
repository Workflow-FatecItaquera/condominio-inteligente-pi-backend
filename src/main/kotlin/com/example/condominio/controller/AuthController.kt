package com.example.condominio.controller

import com.example.condominio.dto.CredenciaisDTO
import com.example.condominio.dto.UsuarioCadastroDTO
import com.example.condominio.model.Usuario
import com.example.condominio.security.JwtUtils
import com.example.condominio.security.Papeis
import com.example.condominio.security.UserDetailImplementation
import com.example.condominio.service.UsuarioService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.media.ExampleObject
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.security.authentication.AuthenticationManager
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@Tag(name = "Autenticação", description = "Login e cadastro de moradores. Endpoints públicos (não exigem token).")
@RequestMapping("/auth")
class AuthController(
    private val service: UsuarioService,
    private val jwt: JwtUtils,
    private val authenticationManager: AuthenticationManager
) {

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
        ApiResponse(
            responseCode = "401",
            description = "Credenciais inválidas ou usuário desativado",
            content = [Content(mediaType = "application/json", schema = Schema(type = "string"),
                examples = [ExampleObject(value = "Credenciais inválidas")])]
        )
    )
    @PostMapping("/login", "/signin")
    fun login(@RequestBody credenciaisDTO: CredenciaisDTO): ResponseEntity<Any> {
        return try {
            val authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken(
                    credenciaisDTO.email,
                    credenciaisDTO.senha
                )
            )

            val userDetails = authentication.principal as UserDetailImplementation

            if (!userDetails.isEnabled) {
                return ResponseEntity
                    .status(HttpStatus.UNAUTHORIZED)
                    .body("Usuário desativado")
            }

            // O frontend exige ao menos um perfil no token. MORADOR aqui é só indicação de tela
            // para contas sem vínculo: as autoridades reais são relidas do banco a cada requisição.
            val roles = userDetails.authorities.map { it.authority }
                .ifEmpty { listOf("ROLE_${Papeis.MORADOR}") }
            val claims = mapOf(
                "roles" to roles,
                "email" to userDetails.username,
                "usuarioId" to requireNotNull(userDetails.usuario.id),
                "papelGlobal" to if (userDetails.usuario.ehAdminPlataforma()) "ADMIN" else "USUARIO"
            )
            service.registrarAcesso(requireNotNull(userDetails.usuario.id))

            val token = jwt.generateToken(userDetails.username, claims)

            ResponseEntity.ok(token)

        } catch (e: Exception) {
            ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body("Credenciais inválidas")
        }
    }

    /** O frontend oferece recuperação de senha, que ainda depende de envio de e-mail. */
    @Operation(summary = "Recuperação de senha (ainda indisponível)")
    @PostMapping("/recuperar", "/redefinir")
    fun recuperar(): ResponseEntity<Map<String, String>> =
        ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED)
            .body(mapOf("mensagem" to "A recuperação de senha ainda não está disponível. Procure a administração."))

    @Operation(
        summary = "Cadastra uma nova conta",
        description = "Cria uma conta sem vínculo condominial. Papéis em condomínios vêm de vínculos aprovados."
    )
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Usuário cadastrado com sucesso"),
        ApiResponse(responseCode = "400", description = "Dados inválidos (campos obrigatórios ou formato)"),
        ApiResponse(responseCode = "409", description = "E-mail ou CPF já cadastrado")
    )
    @PostMapping("/register", "/signup")
    fun register(@Valid @RequestBody usuarioCadastroDTO: UsuarioCadastroDTO): ResponseEntity<String> {
        val usuario = Usuario(
            nome = usuarioCadastroDTO.nome,
            cpf = usuarioCadastroDTO.cpf,
            email = usuarioCadastroDTO.email,
            senha = usuarioCadastroDTO.senha,
            telefone = usuarioCadastroDTO.telefone,
            papeis = Papeis.MORADOR,
            active = true
        )
        return if (service.cadastrar(usuario)) {
            ResponseEntity.status(HttpStatus.CREATED).body("Usuário cadastrado com sucesso")
        } else {
            ResponseEntity.status(HttpStatus.CONFLICT).body("E-mail ou CPF já cadastrado")
        }
    }
}
