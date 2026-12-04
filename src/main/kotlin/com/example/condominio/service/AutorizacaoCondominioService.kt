package com.example.condominio.service

import com.example.condominio.model.Apartamento
import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.StatusVinculo
import com.example.condominio.model.Usuario
import com.example.condominio.model.VinculoCondominio
import com.example.condominio.repository.VinculoApartamentoRepository
import com.example.condominio.repository.VinculoCondominioRepository
import com.example.condominio.repository.VinculoPapelRepository
import com.example.condominio.security.*
import org.springframework.http.HttpStatus
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.stereotype.Service
import org.springframework.web.context.request.RequestContextHolder
import org.springframework.web.context.request.ServletRequestAttributes
import org.springframework.web.server.ResponseStatusException

/** Condomínio em uso na tela do cliente. Só reduz listagens: nunca concede acesso. */
const val CABECALHO_CONDOMINIO = "X-Condominio"

/**
 * Única fonte de decisão de acesso a dados de um condomínio. Lê sempre o banco, de modo que
 * suspender um vínculo revoga o acesso mesmo com um token ainda válido.
 */
@Service
class AutorizacaoCondominioService(
    private val vinculos: VinculoCondominioRepository,
    private val papeisVinculo: VinculoPapelRepository,
    private val ocupacoes: VinculoApartamentoRepository
) {

    fun usuarioAtual(): Usuario =
        (SecurityContextHolder.getContext().authentication?.principal as? UserDetailImplementation)?.usuario
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED, "Autenticação necessária")

    private fun usuarioId(): Long = requireNotNull(usuarioAtual().id)

    fun vinculoAtivo(condominioId: Long): VinculoCondominio? =
        vinculos.findByUsuarioIdAndCondominioId(usuarioId(), condominioId)
            ?.takeIf { it.status == StatusVinculo.ATIVO && it.condominio.habilitado() }

    private fun papeisDe(vinculo: VinculoCondominio): Set<PapelCondominio> =
        papeisVinculo.findAllByVinculoId(requireNotNull(vinculo.id)).map { it.papel }.toSet()

    fun papeis(condominioId: Long): Set<PapelCondominio> = vinculoAtivo(condominioId)?.let(::papeisDe).orEmpty()

    private fun contexto(condominioId: Long): ContextoAcesso {
        val vinculo = vinculoAtivo(condominioId)
        return ContextoAcesso(usuarioAtual(), condominioId, vinculo, vinculo?.let(::papeisDe).orEmpty())
    }

    private fun concede(contexto: ContextoAcesso, permissao: Permissao) = contexto.papeis.any { it in permissao.papeis }

    fun pode(condominioId: Long?, permissao: Permissao): Boolean =
        condominioId != null && concede(contexto(condominioId), permissao)

    fun exigir(condominioId: Long?, permissao: Permissao): ContextoAcesso {
        val contexto = contexto(condominioId ?: throw requisicaoInvalida("Condomínio não informado"))
        if (!concede(contexto, permissao)) throw acessoNegado()
        return contexto
    }

    fun exigirMembro(condominioId: Long): ContextoAcesso {
        val contexto = contexto(condominioId)
        if (contexto.vinculo == null) throw acessoNegado()
        return contexto
    }

    /** Responde 404 para não revelar registros de outro condomínio. */
    fun exigirMesmoCondominio(condominioDoRecurso: Long?, condominioId: Long) {
        if (condominioDoRecurso != condominioId) throw naoEncontrado()
    }

    private fun condominiosCom(aceitos: Set<PapelCondominio>): Set<Long> =
        papeisVinculo.findAllByVinculoUsuarioIdAndVinculoStatus(usuarioId(), StatusVinculo.ATIVO)
            .filter { it.vinculo.condominio.habilitado() && it.papel in aceitos }
            .map { requireNotNull(it.vinculo.condominio.id) }
            .toSet()

    private fun condominioEmUso(): Long? =
        (RequestContextHolder.getRequestAttributes() as? ServletRequestAttributes)
            ?.request?.getHeader(CABECALHO_CONDOMINIO)?.toLongOrNull()

    fun escopo(permissao: Permissao): Escopo {
        val alcance = condominiosCom(permissao.papeis)
        val emUso = condominioEmUso() ?: return Escopo(alcance)
        return Escopo(if (emUso in alcance) setOf(emUso) else emptySet())
    }

    fun unidadesDoUsuario(somenteFinanceiras: Boolean = false): List<Apartamento> =
        ocupacoes.findAllByVinculoUsuarioIdAndVinculoStatusAndFimEmIsNull(usuarioId(), StatusVinculo.ATIVO)
            .filter { it.vinculo.condominio.habilitado() && (!somenteFinanceiras || it.responsavelFinanceiro) }
            .map { it.apartamento }

    /** Para listagens por unidade: o papel MORADOR não abre o condomínio inteiro, só as unidades dele. */
    fun escopoUnidades(permissao: Permissao, somenteFinanceiras: Boolean = false): EscopoUnidades {
        val emUso = condominioEmUso()
        val inteiros = condominiosCom(permissao.papeis - PapelCondominio.MORADOR)
        val proprias = if (PapelCondominio.MORADOR in permissao.papeis) {
            val comoMorador = condominiosCom(setOf(PapelCondominio.MORADOR))
            unidadesDoUsuario(somenteFinanceiras)
                .filter { it.condominio.id in comoMorador && (emUso == null || it.condominio.id == emUso) }
                .mapNotNull { it.id }.toSet()
        } else emptySet()
        return EscopoUnidades(if (emUso == null) inteiros else inteiros.filter { it == emUso }.toSet(), proprias)
    }

    fun exigirNaUnidade(
        condominioId: Long, apartamento: Apartamento, permissao: Permissao, somenteFinanceiras: Boolean = false
    ): ContextoAcesso {
        exigirMesmoCondominio(apartamento.condominio.id, condominioId)
        val contexto = exigir(condominioId, permissao)
        if (!escopoUnidades(permissao, somenteFinanceiras).inclui(apartamento)) throw acessoNegado("Unidade não autorizada")
        return contexto
    }
}
