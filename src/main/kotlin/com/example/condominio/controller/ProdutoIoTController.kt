package com.example.condominio.controller

import com.example.condominio.mapper.DispositivoMapper
import com.example.condominio.service.ProdutoIoTService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

@RestController
@Tag(name = "Produtos IoT", description = "Catálogo mínimo, sem venda")
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/produtos-iot")
class ProdutoIoTController(private val service: ProdutoIoTService, private val mapper: DispositivoMapper) {

    @Operation(summary = "Lista os produtos conhecidos")
    @GetMapping
    fun listar() = service.catalogo().map(mapper::toProdutoResponse)
}
