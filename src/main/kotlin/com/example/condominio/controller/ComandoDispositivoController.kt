package com.example.condominio.controller

import com.example.condominio.dto.ComandoDTORequest
import com.example.condominio.dto.ComandoDTOResponse
import com.example.condominio.mapper.ComandoDispositivoMapper
import com.example.condominio.service.ComandoDispositivoService
import com.example.condominio.service.DesfechoDoPedido
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.responses.ApiResponses
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@Tag(name = "Comandos dos dispositivos", description = "Abertura eletrônica simulada (LED verde), com auditoria")
@SecurityRequirement(name = "bearerAuth")
@RequestMapping("/api/condominios/{cid}")
class ComandoDispositivoController(
    private val service: ComandoDispositivoService,
    private val mapper: ComandoDispositivoMapper
) {

    @Operation(summary = "Solicita a abertura (somente portaria). Não há confirmação física do equipamento")
    @ApiResponses(
        ApiResponse(responseCode = "201", description = "Comando aceito pelo transporte"),
        ApiResponse(responseCode = "409", description = "Equipamento não ativado"),
        ApiResponse(responseCode = "502", description = "Falha de comunicação; o pedido fica registrado como FALHOU"),
        ApiResponse(responseCode = "503", description = "Envio desativado ou broker inseguro; registrado como FALHOU")
    )
    @PostMapping("/dispositivos/{id}/comandos")
    fun abrir(
        @PathVariable cid: Long, @PathVariable id: Long, @RequestBody(required = false) dados: ComandoDTORequest?
    ): ResponseEntity<ComandoDTOResponse> {
        val pedido = service.solicitarAbertura(cid, id, dados?.visitaId)
        val status = when (pedido.desfecho) {
            DesfechoDoPedido.ENVIADO -> HttpStatus.CREATED
            DesfechoDoPedido.BLOQUEADO -> HttpStatus.SERVICE_UNAVAILABLE
            DesfechoDoPedido.FALHA_DE_COMUNICACAO -> HttpStatus.BAD_GATEWAY
        }
        return ResponseEntity.status(status).body(mapper.toResponse(pedido.comando))
    }

    @Operation(summary = "Pedidos de abertura de um equipamento, do mais recente para o mais antigo")
    @GetMapping("/dispositivos/{id}/comandos")
    fun listar(
        @PathVariable cid: Long, @PathVariable id: Long,
        @RequestParam(name = "pagina", defaultValue = "0") pagina: Int,
        @RequestParam(name = "tamanho", defaultValue = "20") tamanho: Int
    ) = mapper.toPagina(service.listar(cid, id, pagina, tamanho))

    @Operation(summary = "Resultado de um pedido de abertura")
    @GetMapping("/comandos/{comandoId}")
    fun obter(@PathVariable cid: Long, @PathVariable comandoId: Long) = mapper.toResponse(service.buscar(cid, comandoId))
}
