package com.example.condominio.controller

import com.example.condominio.dto.LogMovimentoDTOResponse
import com.example.condominio.mapper.LogMovimentoMapper
import com.example.condominio.service.LogMovimentoService
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/dispositivos")
class LogMovimentoController(
    private val service: LogMovimentoService,
    private val mapper: LogMovimentoMapper
) {

    @GetMapping("/logs-movimento")
    fun lerTodos(): List<LogMovimentoDTOResponse> {
        return service.lerTodos().map { mapper.toResponse(it) }
    }

    @GetMapping("/{deviceId}")
    fun listarPorDispositivo(@PathVariable("deviceId") deviceId: String): ResponseEntity<List<LogMovimentoDTOResponse>> {
        val resultado = service.listarPorDispositivo(deviceId)

        if (resultado.isEmpty()) {
            return ResponseEntity.notFound().build()
        }

        val resposta = resultado.map {
            mapper.toResponse(it)
        }

        return ResponseEntity.ok(resposta)
    }

    @PostMapping("/{deviceId}/abrir")
    fun abrirPorta(@PathVariable("deviceId") deviceId: String): ResponseEntity<String> {
        service.publicarComandoAbertura(deviceId)
        return ResponseEntity.ok("Comando de abertura enviado com sucesso para o dispositivo: $deviceId")
    }
}