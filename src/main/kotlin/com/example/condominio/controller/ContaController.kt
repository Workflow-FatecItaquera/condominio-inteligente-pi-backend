package com.example.condominio.controller

import com.example.condominio.service.ContaService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@Tag(name = "Minha conta", description = "Dados, condomínios acessíveis e senha da conta autenticada")
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/usuarios/me")
class ContaController(private val service: ContaService) {

    @Operation(summary = "Conta autenticada, com os condomínios que ela alcança")
    @GetMapping
    fun ler(): Map<String, Any?> = service.resumo()

    /** Somente os campos pessoais listados são lidos; papéis e situação enviados no corpo são ignorados. */
    @Operation(summary = "Atualiza o próprio perfil")
    @PutMapping
    fun atualizar(@RequestBody dados: Map<String, String?>): Map<String, Any?> {
        service.atualizarPerfil(dados["nome"], dados["telefone"], dados["foto"], dados["avisosAtivos"])
        return service.resumo()
    }

    @Operation(summary = "Altera a própria senha")
    @PutMapping("/senha")
    fun alterarSenha(@RequestBody dados: Map<String, String?>): ResponseEntity<Void> {
        service.alterarSenha(dados["atual"].orEmpty(), dados["nova"].orEmpty())
        return ResponseEntity.noContent().build()
    }
}
