package com.example.condominio.service

import com.example.condominio.model.*
import com.example.condominio.repository.*
import com.example.condominio.security.conflito
import com.example.condominio.security.naoEncontrado
import com.example.condominio.security.requisicaoInvalida
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Instant

/**
 * Regras de integridade dos vínculos. Não consulta a sessão: quem expõe uma operação na API deve
 * autorizar antes com [AutorizacaoCondominioService] (permissão GERENCIAR_MEMBROS).
 */
@Service
@Transactional
class VinculoService(
    private val usuarios: UsuarioRepository,
    private val condominios: CondominioRepository,
    private val apartamentos: ApartamentoRepository,
    private val vinculos: VinculoCondominioRepository,
    private val papeis: VinculoPapelRepository,
    private val ocupacoes: VinculoApartamentoRepository
) {

    /** Cria ou reativa o vínculo e concede os papéis informados. */
    fun vincular(
        usuarioId: Long, condominioId: Long, novosPapeis: Set<PapelCondominio>, aprovadoPor: VinculoCondominio? = null
    ): VinculoCondominio {
        if (novosPapeis.isEmpty()) throw requisicaoInvalida("Informe ao menos um papel")
        val atual = vinculos.findByUsuarioIdAndCondominioId(usuarioId, condominioId)
        val vinculo = when {
            atual == null -> vinculos.save(
                VinculoCondominio(
                    usuario = usuarios.findByIdAndActiveTrue(usuarioId) ?: throw naoEncontrado("Usuário não encontrado"),
                    condominio = condominios.findByIdAndActiveTrue(condominioId) ?: throw naoEncontrado("Condomínio não encontrado"),
                    aprovadoPor = aprovadoPor
                )
            )
            atual.status != StatusVinculo.ATIVO -> {
                // Um vínculo encerrado ou suspenso não recupera papéis antigos.
                papeis.deleteAll(papeis.findAllByVinculoId(requireNotNull(atual.id)))
                papeis.flush()
                vinculos.save(
                    atual.copy(
                        status = StatusVinculo.ATIVO, dataIngresso = Instant.now(), aprovadoPor = aprovadoPor,
                        encerradoEm = null, motivoEncerramento = null
                    )
                )
            }
            else -> atual
        }
        novosPapeis.forEach { concederPapel(requireNotNull(vinculo.id), it, aprovadoPor) }
        return vinculo
    }

    fun concederPapel(vinculoId: Long, papel: PapelCondominio, concedidoPor: VinculoCondominio? = null): VinculoPapel {
        val vinculo = ativo(vinculoId)
        return papeis.findByVinculoIdAndPapel(vinculoId, papel)
            ?: papeis.save(VinculoPapel(vinculo = vinculo, papel = papel, concedidoPor = concedidoPor))
    }

    fun revogarPapel(vinculoId: Long, papel: PapelCondominio) {
        val linha = papeis.findByVinculoIdAndPapel(vinculoId, papel) ?: return
        if (papel == PapelCondominio.SINDICO) protegerUltimoSindico(linha.vinculo)
        papeis.delete(linha)
    }

    /** Deixa o usuário somente com [papel] naquele condomínio. */
    fun definirPapel(usuarioId: Long, condominioId: Long, papel: PapelCondominio): VinculoCondominio {
        val vinculo = vincular(usuarioId, condominioId, setOf(papel))
        val id = requireNotNull(vinculo.id)
        papeis.findAllByVinculoId(id).filter { it.papel != papel }.forEach { revogarPapel(id, it.papel) }
        return vinculo
    }

    fun associarApartamento(
        vinculoId: Long, apartamentoId: Long, tipo: TipoOcupacao, responsavelFinanceiro: Boolean = false
    ): VinculoApartamento {
        val vinculo = ativo(vinculoId)
        val apartamento = apartamentos.findByIdAndActiveTrue(apartamentoId) ?: throw naoEncontrado("Unidade não encontrada")
        if (apartamento.condominio.id != vinculo.condominio.id) {
            throw requisicaoInvalida("A unidade pertence a outro condomínio")
        }
        if (ocupacoes.findByVinculoIdAndApartamentoIdAndFimEmIsNull(vinculoId, apartamentoId) != null) {
            throw conflito("O membro já está associado a esta unidade")
        }
        return ocupacoes.save(
            VinculoApartamento(
                vinculo = vinculo, apartamento = apartamento, tipo = tipo, responsavelFinanceiro = responsavelFinanceiro
            )
        )
    }

    fun encerrarOcupacao(ocupacaoId: Long) {
        val ocupacao = ocupacoes.findById(ocupacaoId).orElse(null) ?: throw naoEncontrado("Ocupação não encontrada")
        if (ocupacao.fimEm == null) ocupacoes.save(ocupacao.copy(fimEm = Instant.now()))
    }

    fun suspender(vinculoId: Long): VinculoCondominio {
        val vinculo = ativo(vinculoId)
        protegerUltimoSindico(vinculo)
        return vinculos.save(vinculo.copy(status = StatusVinculo.SUSPENSO))
    }

    fun reativar(vinculoId: Long): VinculoCondominio {
        val vinculo = buscar(vinculoId)
        if (vinculo.status != StatusVinculo.SUSPENSO) throw conflito("Somente vínculos suspensos podem ser reativados")
        return vinculos.save(vinculo.copy(status = StatusVinculo.ATIVO))
    }

    fun encerrar(vinculoId: Long, motivo: String? = null): VinculoCondominio {
        val vinculo = buscar(vinculoId)
        protegerUltimoSindico(vinculo)
        ocupacoes.findAllByVinculoIdAndFimEmIsNull(vinculoId).forEach { encerrarOcupacao(requireNotNull(it.id)) }
        papeis.deleteAll(papeis.findAllByVinculoId(vinculoId))
        return vinculos.save(
            vinculo.copy(status = StatusVinculo.ENCERRADO, encerradoEm = Instant.now(), motivoEncerramento = motivo)
        )
    }

    private fun buscar(vinculoId: Long): VinculoCondominio =
        vinculos.findById(vinculoId).orElse(null) ?: throw naoEncontrado("Vínculo não encontrado")

    private fun ativo(vinculoId: Long): VinculoCondominio =
        buscar(vinculoId).also { if (it.status != StatusVinculo.ATIVO) throw conflito("O vínculo não está ativo") }

    private fun protegerUltimoSindico(vinculo: VinculoCondominio) {
        if (vinculo.status != StatusVinculo.ATIVO) return
        val sindicos = papeis.findAllByVinculoCondominioIdAndPapelAndVinculoStatus(
            requireNotNull(vinculo.condominio.id), PapelCondominio.SINDICO, StatusVinculo.ATIVO
        ).map { it.vinculo.id }
        if (sindicos == listOf(vinculo.id)) throw conflito("Indique outro síndico antes de remover o atual")
    }
}
