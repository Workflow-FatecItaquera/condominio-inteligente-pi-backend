package com.example.condominio.service

import com.example.condominio.model.*
import com.example.condominio.repository.*
import com.example.condominio.security.Permissao
import com.example.condominio.security.Permissao.CONSULTAR_MEMBROS
import com.example.condominio.security.Permissao.GERENCIAR_MEMBROS
import com.example.condominio.security.acessoNegado
import com.example.condominio.security.conflito
import com.example.condominio.security.naoEncontrado
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/** Gestão de membros e unidades com autorização. As regras de integridade ficam no [VinculoService]. */
@Service
@Transactional
class MembroService(
    private val vinculos: VinculoCondominioRepository,
    private val papeis: VinculoPapelRepository,
    private val ocupacoes: VinculoApartamentoRepository,
    private val regras: VinculoService,
    private val autorizacao: AutorizacaoCondominioService
) {

    private fun alcancados(permissao: Permissao): List<VinculoCondominio> {
        val escopo = autorizacao.escopo(permissao)
        return if (escopo.total) vinculos.findAll() else vinculos.findAllByCondominioIdIn(escopo.condominios)
    }

    fun listar(): List<VinculoCondominio> = alcancados(CONSULTAR_MEMBROS)

    fun buscar(id: Long): VinculoCondominio? =
        vinculos.findById(id).orElse(null)?.takeIf { autorizacao.pode(it.condominio.id, CONSULTAR_MEMBROS) }

    fun papeisDe(vinculoId: Long): List<PapelCondominio> = papeis.findAllByVinculoId(vinculoId).map { it.papel }.sorted()

    fun unidadesDe(vinculoId: Long): List<VinculoApartamento> = ocupacoes.findAllByVinculoIdAndFimEmIsNull(vinculoId)

    /**
     * Ninguém altera o próprio vínculo por aqui, e somente a plataforma suspende ou desliga um síndico.
     */
    fun podeAlterar(vinculo: VinculoCondominio): Boolean {
        val admin = autorizacao.ehAdminPlataforma()
        if (!autorizacao.pode(vinculo.condominio.id, GERENCIAR_MEMBROS)) return false
        if (admin) return true
        return vinculo.usuario.id != autorizacao.usuarioAtual().id &&
            PapelCondominio.SINDICO !in papeisDe(requireNotNull(vinculo.id))
    }

    private fun alteravel(id: Long): VinculoCondominio {
        val vinculo = buscar(id) ?: throw naoEncontrado("Membro não encontrado")
        autorizacao.exigir(vinculo.condominio.id, GERENCIAR_MEMBROS)
        if (!podeAlterar(vinculo)) throw acessoNegado("Somente a plataforma altera este vínculo")
        return vinculo
    }

    fun suspender(id: Long) {
        regras.suspender(requireNotNull(alteravel(id).id))
    }

    fun reativar(id: Long) {
        regras.reativar(requireNotNull(alteravel(id).id))
    }

    fun encerrar(id: Long, motivo: String?) {
        val vinculo = alteravel(id)
        if (vinculo.status == StatusVinculo.ENCERRADO) throw conflito("O vínculo já foi encerrado")
        regras.encerrar(requireNotNull(vinculo.id), motivo?.take(255))
    }

    fun ocupacoesAdministradas(): List<VinculoApartamento> =
        alcancados(GERENCIAR_MEMBROS).flatMap { ocupacoes.findAllByVinculoId(requireNotNull(it.id)) }

    fun buscarOcupacao(id: Long): VinculoApartamento? =
        ocupacoes.findById(id).orElse(null)?.takeIf { autorizacao.pode(it.vinculo.condominio.id, GERENCIAR_MEMBROS) }

    /** Associa um membro a uma unidade do mesmo condomínio, concedendo o papel de morador se faltar. */
    fun associar(vinculoId: Long, apartamentoId: Long, tipo: TipoOcupacao, responsavelFinanceiro: Boolean): VinculoApartamento {
        val vinculo = buscar(vinculoId) ?: throw naoEncontrado("Membro não encontrado")
        val contexto = autorizacao.exigir(vinculo.condominio.id, GERENCIAR_MEMBROS)
        val ocupacao = regras.associarApartamento(vinculoId, apartamentoId, tipo, responsavelFinanceiro)
        regras.concederPapel(vinculoId, PapelCondominio.MORADOR, contexto.vinculo)
        return ocupacao
    }

    /** Sem nenhuma unidade, o papel de morador deixa de valer; sem papel algum, o vínculo termina. */
    fun desocupar(ocupacaoId: Long) {
        val ocupacao = buscarOcupacao(ocupacaoId) ?: throw naoEncontrado("Ocupação não encontrada")
        autorizacao.exigir(ocupacao.vinculo.condominio.id, GERENCIAR_MEMBROS)
        if (ocupacao.fimEm != null) throw conflito("A ocupação já foi encerrada")
        val vinculoId = requireNotNull(ocupacao.vinculo.id)
        regras.encerrarOcupacao(ocupacaoId)
        if (ocupacoes.findAllByVinculoIdAndFimEmIsNull(vinculoId).isNotEmpty()) return
        val atuais = papeisDe(vinculoId)
        if (atuais == listOf(PapelCondominio.MORADOR)) regras.encerrar(vinculoId, "Sem unidade associada")
        else regras.revogarPapel(vinculoId, PapelCondominio.MORADOR)
    }
}
