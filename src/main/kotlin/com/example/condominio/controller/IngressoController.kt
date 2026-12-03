package com.example.condominio.controller

import com.example.condominio.model.Condominio
import com.example.condominio.repository.ApartamentoRepository
import com.example.condominio.repository.CondominioRepository
import com.example.condominio.security.naoEncontrado
import com.example.condominio.service.AutorizacaoCondominioService
import com.example.condominio.service.CondominioService
import com.example.condominio.service.SolicitacaoIngressoService
import com.example.condominio.service.nomeDaUnidade
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

/** Descoberta de condomínios, decisões pendentes e verificação pela plataforma. */
@RestController
@Tag(name = "Ingresso", description = "Pesquisa de condomínios, aprovações e verificação")
@SecurityRequirement(name = "bearerAuth")
class IngressoController(
    private val condominios: CondominioService,
    private val repositorio: CondominioRepository,
    private val apartamentos: ApartamentoRepository,
    private val solicitacoes: SolicitacaoIngressoService,
    private val autorizacao: AutorizacaoCondominioService
) {

    /** Somente identificação: sem CNPJ, contatos ou endereço completo. */
    private fun publico(c: Condominio): Map<String, Any?> =
        mapOf("id" to c.id, "nome" to c.nome, "bairro" to c.bairro, "cidade" to c.cidade, "uf" to c.uf)

    @Operation(summary = "Pesquisa condomínios verificados")
    @GetMapping("/api/condominios/busca", "/api/primeiro-acesso/condominios")
    fun pesquisar(@RequestParam(name = "q", defaultValue = "") termo: String) =
        condominios.buscarDisponiveis(termo).map(::publico)

    @Operation(summary = "Unidades que podem ser escolhidas em um pedido de morador")
    @GetMapping("/api/primeiro-acesso/condominios/{cid}/apartamentos")
    fun unidades(@PathVariable("cid") cid: Long): List<Map<String, Any?>> {
        repositorio.findByIdAndActiveTrue(cid)?.takeIf(solicitacoes::aceitaPedidos)
            ?: throw naoEncontrado("Condomínio não encontrado")
        return apartamentos.findAllByCondominioIdInAndActiveTrue(listOf(cid))
            .sortedWith(compareBy({ it.bloco }, { it.numero }))
            .map { mapOf("id" to it.id, "nome" to nomeDaUnidade(it)) }
    }

    @Operation(summary = "Pendências que a sessão pode decidir")
    @GetMapping("/api/aprovacoes")
    fun aprovacoes(@RequestParam(name = "condominioId", required = false) condominioId: Long?): List<Map<String, Any?>> {
        val pedidos = solicitacoes.pendentesParaDecidir()
            .filter { condominioId == null || it.condominio.id == condominioId }
            .map {
                val alvo = it.apartamento?.let(::nomeDaUnidade) ?: "Portaria"
                mapOf("id" to it.id, "recurso" to "vinculos", "tituloExibicao" to "${it.usuario.nome} · $alvo · ${it.condominio.nome}")
            }
        val verificacoes = if (autorizacao.ehAdminPlataforma() && condominioId == null) {
            condominios.aguardandoVerificacao()
                .map { mapOf("id" to it.id, "recurso" to "condominios", "tituloExibicao" to "Verificar · ${it.nome}") }
        } else emptyList()
        return verificacoes + pedidos
    }

    @Operation(summary = "Condomínios aguardando verificação (administrador)")
    @GetMapping("/admin/verificacoes")
    fun pendentes() = condominios.aguardandoVerificacao()
        .map { publico(it) + mapOf("cnpj" to it.cnpj, "solicitante" to it.criadoPor?.nome) }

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
