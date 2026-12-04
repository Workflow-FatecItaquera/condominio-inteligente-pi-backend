package com.example.condominio.controller

import com.example.condominio.dto.ContaDTOResponse
import com.example.condominio.dto.PerfilDTORequest
import com.example.condominio.dto.SenhaDTORequest
import com.example.condominio.service.ContaService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@Tag(name = "Minha conta", description = "Dados, condomínios acessíveis e senha da conta autenticada")
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/usuarios/me")
class ContaController(private val service: ContaService) {

    @Operation(summary = "Conta autenticada, com os condomínios que ela alcança")
    @GetMapping
    fun ler(): ContaDTOResponse = service.resumo()

    @Operation(summary = "Atualiza o próprio perfil")
    @PutMapping
    fun atualizar(@RequestBody dados: PerfilDTORequest): ContaDTOResponse {
        service.atualizarPerfil(dados.nome, dados.telefone, dados.foto, dados.avisosAtivos)
        return service.resumo()
    }

    @Operation(summary = "Altera a própria senha")
    @PutMapping("/senha")
    fun alterarSenha(@RequestBody dados: SenhaDTORequest): ResponseEntity<Void> {
        service.alterarSenha(dados.atual.orEmpty(), dados.nova.orEmpty())
        return ResponseEntity.noContent().build()
    }
}
