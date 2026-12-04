package com.example.condominio.controller

import com.example.condominio.dto.AprovacaoDTOResponse
import com.example.condominio.dto.CondominioPublicoDTOResponse
import com.example.condominio.dto.UnidadeDTOResponse
import com.example.condominio.mapper.ApartamentoMapper
import com.example.condominio.mapper.CondominioMapper
import com.example.condominio.mapper.SolicitacaoIngressoMapper
import com.example.condominio.model.TipoDonoImagem
import com.example.condominio.service.CondominioService
import com.example.condominio.service.FotoCadastroService
import com.example.condominio.service.SolicitacaoIngressoService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@Tag(name = "Ingresso", description = "Pesquisa de condomínios e pedidos de acesso")
@SecurityRequirement(name = "bearerAuth")
class IngressoController(
    private val condominios: CondominioService,
    private val solicitacoes: SolicitacaoIngressoService,
    private val condominioMapper: CondominioMapper,
    private val apartamentoMapper: ApartamentoMapper,
    private val solicitacaoMapper: SolicitacaoIngressoMapper,
    private val fotos: FotoCadastroService
) {

    @Operation(summary = "Pesquisa condomínios que aceitam pedidos de acesso")
    @GetMapping("/api/condominios/busca", "/api/primeiro-acesso/condominios")
    fun pesquisar(@RequestParam(name = "q", defaultValue = "") termo: String): List<CondominioPublicoDTOResponse> {
        val achados = condominios.buscarDisponiveis(termo)
        val versoes = fotos.versoes(TipoDonoImagem.CONDOMINIO, achados.map { it.id })
        return achados.map { condominioMapper.toPublicoResponse(it, versoes[it.id]) }
    }

    @Operation(summary = "Baixa a foto de um condomínio que aparece na busca")
    @GetMapping("/api/primeiro-acesso/condominios/{cid}/foto")
    fun foto(@PathVariable("cid") cid: Long) = respostaDeImagem(fotos.obterNaBusca(cid))

    @Operation(summary = "Unidades que podem ser escolhidas em um pedido de morador")
    @GetMapping("/api/primeiro-acesso/condominios/{cid}/apartamentos")
    fun unidades(@PathVariable("cid") cid: Long): List<UnidadeDTOResponse> =
        solicitacoes.unidadesParaPedido(cid).map(apartamentoMapper::toUnidadeResponse)

    @Operation(summary = "Pedidos de acesso que o síndico pode decidir")
    @GetMapping("/api/aprovacoes")
    fun aprovacoes(@RequestParam(name = "condominioId", required = false) condominioId: Long?): List<AprovacaoDTOResponse> =
        solicitacoes.pendentesParaDecidir()
            .filter { condominioId == null || it.condominio.id == condominioId }
            .map(solicitacaoMapper::toAprovacaoResponse)
}
