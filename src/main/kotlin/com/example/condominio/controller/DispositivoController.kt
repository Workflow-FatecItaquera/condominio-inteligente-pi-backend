package com.example.condominio.controller

import com.example.condominio.dto.AtivacaoRequest
import com.example.condominio.dto.DispositivoConfiguracaoRequest
import com.example.condominio.mapper.DispositivoMapper
import com.example.condominio.service.DispositivoService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.*

@RestController
@Tag(name = "Dispositivos", description = "Equipamentos Lumen Access do condomínio")
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/condominios/{cid}/dispositivos")
class DispositivoController(private val service: DispositivoService, private val mapper: DispositivoMapper) {

    @Operation(summary = "Lista os equipamentos do condomínio (portaria e síndico)")
    @GetMapping
    fun listar(@PathVariable cid: Long) = service.listar(cid).map(mapper::toResponse)

    @Operation(summary = "Detalhes técnicos de um equipamento")
    @GetMapping("/{id}")
    fun obter(@PathVariable cid: Long, @PathVariable id: Long) = mapper.toResponse(service.buscar(cid, id))

    @Operation(summary = "Ativa no condomínio um equipamento autorizado, com o código de ativação (síndico)")
    @PostMapping("/ativar")
    fun ativar(@PathVariable cid: Long, @Valid @RequestBody dados: AtivacaoRequest) =
        mapper.toResponse(service.ativar(cid, dados))

    @Operation(summary = "Altera nome de exibição, localização e área comum (síndico)")
    @PutMapping("/{id}")
    fun configurar(
        @PathVariable cid: Long, @PathVariable id: Long, @Valid @RequestBody dados: DispositivoConfiguracaoRequest
    ) = mapper.toResponse(service.configurar(cid, id, dados))

    @Operation(summary = "Desativa o equipamento (síndico)")
    @PostMapping("/{id}/desativar")
    fun desativar(@PathVariable cid: Long, @PathVariable id: Long) = mapper.toResponse(service.desativar(cid, id))
}
