package com.example.condominio.service

import com.example.condominio.model.*
import com.example.condominio.repository.*
import com.example.condominio.security.Permissao.GERENCIAR_MEMBROS
import com.example.condominio.security.acessoNegado
import com.example.condominio.security.conflito
import com.example.condominio.security.naoEncontrado
import com.example.condominio.security.requisicaoInvalida
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

@Service
@Transactional
class SolicitacaoIngressoService(
    private val solicitacoes: SolicitacaoIngressoRepository,
    private val condominios: CondominioRepository,
    private val apartamentos: ApartamentoRepository,
    private val vinculos: VinculoCondominioRepository,
    private val papeis: VinculoPapelRepository,
    private val ocupacoes: VinculoApartamentoRepository,
    private val autorizacao: AutorizacaoCondominioService,
    private val membros: VinculoService
) {

    private val limitePendentes = 10

    /** Condomínios que aceitam pedidos: verificados, ativos e visíveis na busca. */
    fun aceitaPedidos(condominio: Condominio) = condominio.active &&
        condominio.statusVerificacao == StatusVerificacao.VERIFICADO && condominio.visivelNaBusca

    fun unidadesParaPedido(condominioId: Long): List<Apartamento> {
        condominios.findByIdAndActiveTrue(condominioId)?.takeIf(::aceitaPedidos)
            ?: throw naoEncontrado("Condomínio não encontrado")
        return apartamentos.findAllByCondominioIdInAndActiveTrue(listOf(condominioId))
            .sortedWith(compareBy({ it.bloco }, { it.numero }))
    }

    /** Pedidos da própria conta e os dos condomínios que ela administra. */
    fun visiveis(): List<SolicitacaoIngresso> {
        val eu = requireNotNull(autorizacao.usuarioAtual().id)
        val escopo = autorizacao.escopo(GERENCIAR_MEMBROS)
        val administradas = if (escopo.total) solicitacoes.findAll() else solicitacoes.findAllByCondominioIdIn(escopo.condominios)
        return (solicitacoes.findAllByUsuarioId(eu) + administradas).distinctBy { it.id }.sortedByDescending { it.id }
    }

    /** Um pedido aprovado passa a "Encerrado" quando o acesso que ele gerou deixa de existir. */
    fun situacao(solicitacao: SolicitacaoIngresso): String = when (solicitacao.status) {
        StatusSolicitacao.PENDENTE -> "Aguardando"
        StatusSolicitacao.RECUSADA -> "Recusado"
        StatusSolicitacao.CANCELADA -> "Encerrado"
        StatusSolicitacao.APROVADA -> if (acessoVigente(solicitacao)) "Aprovado" else "Encerrado"
    }

    private fun acessoVigente(solicitacao: SolicitacaoIngresso): Boolean {
        val vinculo = vinculos.findByUsuarioIdAndCondominioId(
            requireNotNull(solicitacao.usuario.id), requireNotNull(solicitacao.condominio.id)
        )?.takeIf { it.status != StatusVinculo.ENCERRADO } ?: return false
        val vinculoId = requireNotNull(vinculo.id)
        val unidadeId = solicitacao.apartamento?.id
            ?: return papeis.findByVinculoIdAndPapel(vinculoId, solicitacao.papel) != null
        return ocupacoes.findByVinculoIdAndApartamentoIdAndFimEmIsNull(vinculoId, unidadeId) != null
    }

    fun buscarVisivel(id: Long): SolicitacaoIngresso? {
        val solicitacao = solicitacoes.findById(id).orElse(null) ?: return null
        val minha = solicitacao.usuario.id == autorizacao.usuarioAtual().id
        return solicitacao.takeIf { minha || autorizacao.pode(it.condominio.id, GERENCIAR_MEMBROS) }
    }

    /**
     * Morador informa a unidade; portaria informa o condomínio. A conta vem sempre da sessão.
     * A função de síndico nunca é obtida por este caminho.
     */
    fun solicitar(papel: PapelCondominio, condominioId: Long?, apartamentoId: Long?): SolicitacaoIngresso {
        val usuario = autorizacao.usuarioAtual()
        val usuarioId = requireNotNull(usuario.id)
        val apartamento = when (papel) {
            PapelCondominio.SINDICO -> throw acessoNegado("A função de síndico não pode ser solicitada")
            PapelCondominio.PORTARIA -> {
                if (apartamentoId != null) throw requisicaoInvalida("O pedido de portaria não indica unidade")
                null
            }
            PapelCondominio.MORADOR -> {
                val unidade = apartamentoId?.let(apartamentos::findByIdAndActiveTrue)
                    ?: throw if (apartamentoId == null) requisicaoInvalida("Informe a unidade") else naoEncontrado("Unidade não encontrada")
                if (condominioId != null && condominioId != unidade.condominio.id) {
                    throw requisicaoInvalida("A unidade pertence a outro condomínio")
                }
                unidade
            }
        }
        val condominio = apartamento?.condominio
            ?: condominios.findByIdAndActiveTrue(condominioId ?: throw requisicaoInvalida("Informe o condomínio"))
            ?: throw naoEncontrado("Condomínio não encontrado")
        // Condomínio não verificado ou oculto responde como inexistente.
        if (!aceitaPedidos(condominio)) throw naoEncontrado("Condomínio não encontrado")
        val cid = requireNotNull(condominio.id)

        val vinculo = vinculos.findByUsuarioIdAndCondominioId(usuarioId, cid)
        // Um membro suspenso não recupera o acesso abrindo um pedido novo.
        if (vinculo?.status == StatusVinculo.SUSPENSO) throw acessoNegado("Seu acesso a este condomínio está suspenso")
        if (vinculo?.status == StatusVinculo.ATIVO) {
            val vinculoId = requireNotNull(vinculo.id)
            if (apartamento != null &&
                ocupacoes.findByVinculoIdAndApartamentoIdAndFimEmIsNull(vinculoId, requireNotNull(apartamento.id)) != null
            ) throw conflito("Você já está associado a esta unidade")
            if (papel == PapelCondominio.PORTARIA && papeis.findByVinculoIdAndPapel(vinculoId, papel) != null) {
                throw conflito("Você já atua na portaria deste condomínio")
            }
        }
        val abertas = solicitacoes.findAllByUsuarioIdAndCondominioIdAndPapelAndStatus(usuarioId, cid, papel, StatusSolicitacao.PENDENTE)
        if (abertas.any { it.apartamento?.id == apartamento?.id }) throw conflito("Já existe um pedido aguardando análise")
        if (solicitacoes.countByUsuarioIdAndStatus(usuarioId, StatusSolicitacao.PENDENTE) >= limitePendentes) {
            throw conflito("Limite de pedidos pendentes atingido")
        }
        return solicitacoes.save(
            SolicitacaoIngresso(usuario = usuario, condominio = condominio, apartamento = apartamento, papel = papel)
        )
    }

    /** Somente quem pediu pode desistir, e apenas enquanto aguarda análise. */
    fun cancelar(id: Long) {
        val solicitacao = buscarVisivel(id) ?: throw naoEncontrado()
        if (solicitacao.usuario.id != autorizacao.usuarioAtual().id) throw acessoNegado("Somente quem pediu pode cancelar")
        exigirPendente(solicitacao)
        solicitacoes.save(solicitacao.copy(status = StatusSolicitacao.CANCELADA, decididaEm = Instant.now()))
    }

    fun pendentesParaDecidir(): List<SolicitacaoIngresso> {
        val escopo = autorizacao.escopo(GERENCIAR_MEMBROS)
        return solicitacoes.findAllByStatus(StatusSolicitacao.PENDENTE)
            .filter { escopo.inclui(it.condominio.id) }
            .sortedBy { it.id }
    }

    /**
     * Transforma o pedido em vínculo, papel e ocupação na mesma transação: ou tudo vale, ou nada.
     * Sem [responsavelFinanceiro] informado, assume a cobrança quem chega primeiro à unidade.
     */
    fun aprovar(id: Long, tipo: TipoOcupacao = TipoOcupacao.PROPRIETARIO, responsavelFinanceiro: Boolean? = null) {
        val (solicitacao, aprovador) = decisao(id)
        val condominio = solicitacao.condominio
        if (!condominio.habilitado()) throw conflito("O condomínio não está habilitado")
        if (!solicitacao.usuario.active) throw conflito("A conta que fez o pedido está desativada")
        val usuarioId = requireNotNull(solicitacao.usuario.id)
        val cid = requireNotNull(condominio.id)
        if (vinculos.findByUsuarioIdAndCondominioId(usuarioId, cid)?.status == StatusVinculo.SUSPENSO) {
            throw conflito("O vínculo desta conta está suspenso; reative-o antes de aprovar")
        }
        val vinculo = membros.vincular(usuarioId, cid, setOf(solicitacao.papel), aprovador)
        solicitacao.apartamento?.let { unidade ->
            val unidadeId = requireNotNull(unidade.id)
            if (apartamentos.findByIdAndActiveTrue(unidadeId) == null) throw conflito("A unidade foi arquivada")
            val vinculoId = requireNotNull(vinculo.id)
            if (ocupacoes.findByVinculoIdAndApartamentoIdAndFimEmIsNull(vinculoId, unidadeId) == null) {
                val financeiro = responsavelFinanceiro
                    ?: ocupacoes.findAllByApartamentoIdAndFimEmIsNull(unidadeId).none { it.responsavelFinanceiro }
                membros.associarApartamento(vinculoId, unidadeId, tipo, financeiro)
            }
        }
        solicitacoes.save(
            solicitacao.copy(status = StatusSolicitacao.APROVADA, decididaEm = Instant.now(), decididaPor = aprovador)
        )
    }

    fun recusar(id: Long, motivo: String? = null) {
        val (solicitacao, aprovador) = decisao(id)
        if (motivo != null && motivo.length > 255) throw requisicaoInvalida("O motivo aceita até 255 caracteres")
        solicitacoes.save(
            solicitacao.copy(
                status = StatusSolicitacao.RECUSADA, decididaEm = Instant.now(), decididaPor = aprovador, motivo = motivo
            )
        )
    }

    /** Pedido de condomínio que a sessão não administra responde como inexistente. */
    private fun decisao(id: Long): Pair<SolicitacaoIngresso, VinculoCondominio?> {
        val solicitacao = buscarVisivel(id) ?: throw naoEncontrado("Pedido não encontrado")
        val contexto = autorizacao.exigir(solicitacao.condominio.id, GERENCIAR_MEMBROS)
        exigirPendente(solicitacao)
        return solicitacao to contexto.vinculo
    }

    private fun exigirPendente(solicitacao: SolicitacaoIngresso) {
        if (solicitacao.status != StatusSolicitacao.PENDENTE) throw conflito("O pedido já foi encerrado")
    }
}
