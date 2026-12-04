package com.example.condominio.controller

import com.example.condominio.dto.AprovacaoDTOResponse
import com.example.condominio.dto.CondominioPublicoDTOResponse
import com.example.condominio.dto.CondominioVerificacaoDTOResponse
import com.example.condominio.dto.UnidadeDTOResponse
import com.example.condominio.mapper.ApartamentoMapper
import com.example.condominio.mapper.CondominioMapper
import com.example.condominio.mapper.SolicitacaoIngressoMapper
import com.example.condominio.service.AutorizacaoCondominioService
import com.example.condominio.service.CondominioService
import com.example.condominio.service.SolicitacaoIngressoService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@Tag(name = "Ingresso", description = "Pesquisa de condomínios, aprovações e verificação")
@SecurityRequirement(name = "bearerAuth")
class IngressoController(
    private val condominios: CondominioService,
    private val solicitacoes: SolicitacaoIngressoService,
    private val autorizacao: AutorizacaoCondominioService,
    private val condominioMapper: CondominioMapper,
    private val apartamentoMapper: ApartamentoMapper,
    private val solicitacaoMapper: SolicitacaoIngressoMapper
) {

    @Operation(summary = "Pesquisa condomínios verificados")
    @GetMapping("/api/condominios/busca", "/api/primeiro-acesso/condominios")
    fun pesquisar(@RequestParam(name = "q", defaultValue = "") termo: String): List<CondominioPublicoDTOResponse> =
        condominios.buscarDisponiveis(termo).map(condominioMapper::toPublicoResponse)

    @Operation(summary = "Unidades que podem ser escolhidas em um pedido de morador")
    @GetMapping("/api/primeiro-acesso/condominios/{cid}/apartamentos")
    fun unidades(@PathVariable("cid") cid: Long): List<UnidadeDTOResponse> =
        solicitacoes.unidadesParaPedido(cid).map(apartamentoMapper::toUnidadeResponse)

    @Operation(summary = "Pendências que a sessão pode decidir")
    @GetMapping("/api/aprovacoes")
    fun aprovacoes(@RequestParam(name = "condominioId", required = false) condominioId: Long?): List<AprovacaoDTOResponse> {
        val pedidos = solicitacoes.pendentesParaDecidir()
            .filter { condominioId == null || it.condominio.id == condominioId }
            .map(solicitacaoMapper::toAprovacaoResponse)
        val verificacoes = if (autorizacao.ehAdminPlataforma() && condominioId == null) {
            condominios.aguardandoVerificacao().map(condominioMapper::toAprovacaoResponse)
        } else emptyList()
        return verificacoes + pedidos
    }

    @Operation(summary = "Condomínios aguardando verificação (administrador)")
    @GetMapping("/admin/verificacoes")
    fun pendentes(): List<CondominioVerificacaoDTOResponse> =
        condominios.aguardandoVerificacao().map(condominioMapper::toVerificacaoResponse)

    @PostMapping("/admin/verificacoes/{id}/aprovar")
    fun aprovar(@PathVariable("id") id: Long): ResponseEntity<Void> {
        condominios.verificar(id, true)
        return ResponseEntity.noContent().build()
    }

    @PostMapping("/admin/verificacoes/{id}/recusar")
    fun recusar(@PathVariable("id") id: Long): ResponseEntity<Void> {
        condominios.verificar(id, false)
        return ResponseEntity.noContent().build()
    }
}
