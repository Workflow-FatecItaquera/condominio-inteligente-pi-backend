package com.example.condominio.service

import com.example.condominio.model.AreaComum
import com.example.condominio.model.Reserva
import com.example.condominio.model.StatusVinculo
import com.example.condominio.model.Usuario
import com.example.condominio.repository.AreaComumRepository
import com.example.condominio.repository.ReservaRepository
import com.example.condominio.repository.UsuarioRepository
import com.example.condominio.repository.VinculoCondominioRepository
import com.example.condominio.security.Permissao.CONSULTAR_RESERVAS
import com.example.condominio.security.Permissao.GERENCIAR_RESERVAS
import com.example.condominio.security.Permissao.RESERVAR
import com.example.condominio.security.Permissao.VER_CONDOMINIO
import com.example.condominio.security.acessoNegado
import com.example.condominio.security.conflito
import com.example.condominio.security.naoEncontrado
import com.example.condominio.security.requisicaoInvalida
import org.springframework.stereotype.Service

@Service
class ReservaService(
    private val repository: ReservaRepository,
    private val areas: AreaComumRepository,
    private val usuarios: UsuarioRepository,
    private val vinculos: VinculoCondominioRepository,
    private val autorizacao: AutorizacaoCondominioService
) {

    private fun filtroDeVisiveis(): (Reserva) -> Boolean {
        val todas = autorizacao.escopo(CONSULTAR_RESERVAS)
        val membro = autorizacao.escopo(VER_CONDOMINIO)
        val usuarioId = autorizacao.usuarioAtual().id
        return { reserva ->
            val condominioId = reserva.areaComum.condominio.id
            todas.inclui(condominioId) || (reserva.usuario.id == usuarioId && membro.inclui(condominioId))
        }
    }

    fun lerTodos(): List<Reserva> {
        val todas = autorizacao.escopo(CONSULTAR_RESERVAS)
        if (todas.total) return repository.findAllByActiveTrue()
        return repository.buscarVisiveis(
            todas.condominios,
            requireNotNull(autorizacao.usuarioAtual().id),
            autorizacao.escopo(VER_CONDOMINIO).condominios
        )
    }

    fun lerPorId(id: Long): Reserva? = repository.findByIdAndActiveTrue(id)?.takeIf(filtroDeVisiveis())

    private fun area(reserva: Reserva): AreaComum =
        reserva.areaComum.id?.let(areas::findByIdAndActiveTrue) ?: throw naoEncontrado("Área comum não encontrada")

    /** Só quem gerencia reservas pode reservar em nome de outro membro do mesmo condomínio. */
    private fun responsavel(informado: Long?, condominioId: Long): Usuario {
        val atual = autorizacao.usuarioAtual()
        if (informado == atual.id) return atual
        if (!autorizacao.pode(condominioId, GERENCIAR_RESERVAS)) {
            throw acessoNegado("Não é possível reservar em nome de outra pessoa")
        }
        val outro = informado?.let(usuarios::findByIdAndActiveTrue) ?: throw naoEncontrado("Usuário não encontrado")
        val membro = vinculos.findByUsuarioIdAndCondominioId(requireNotNull(outro.id), condominioId)
        if (!autorizacao.ehAdminPlataforma() && membro?.status != StatusVinculo.ATIVO) {
            throw requisicaoInvalida("O responsável não é membro deste condomínio")
        }
        return outro
    }

    private fun exigirAlteracao(reserva: Reserva) {
        val condominioId = reserva.areaComum.condominio.id
        if (autorizacao.pode(condominioId, GERENCIAR_RESERVAS)) return
        autorizacao.exigir(condominioId, RESERVAR)
        if (reserva.usuario.id != autorizacao.usuarioAtual().id) throw acessoNegado()
    }

    private fun exigirPeriodoLivre(reserva: Reserva, area: AreaComum, ignorar: Long) {
        if (!reserva.fim.isAfter(reserva.inicio)) throw requisicaoInvalida("O término precisa ser posterior ao início")
        if (repository.existeSobreposicao(requireNotNull(area.id), reserva.inicio, reserva.fim, ignorar)) {
            throw conflito("Este período já está reservado")
        }
    }

    fun cadastrar(reserva: Reserva) {
        val area = area(reserva)
        val condominioId = autorizacao.exigir(area.condominio.id, RESERVAR).condominioId
        exigirPeriodoLivre(reserva, area, 0)
        repository.save(reserva.copy(areaComum = area, usuario = responsavel(reserva.usuario.id, condominioId)))
    }

    fun apagar(id: Long): Boolean {
        val reserva = lerPorId(id) ?: return false
        exigirAlteracao(reserva)
        repository.save(reserva.copy(active = false))
        return true
    }

    fun atualizar(id: Long, reserva: Reserva): Boolean {
        val existente = lerPorId(id) ?: return false
        exigirAlteracao(existente)
        val condominioId = requireNotNull(existente.areaComum.condominio.id)
        val area = area(reserva)
        if (area.condominio.id != condominioId) throw requisicaoInvalida("A área pertence a outro condomínio")
        exigirPeriodoLivre(reserva, area, id)
        val usuario = if (reserva.usuario.id == existente.usuario.id) existente.usuario
        else responsavel(reserva.usuario.id, condominioId)
        repository.save(reserva.copy(id = id, areaComum = area, usuario = usuario, active = existente.active))
        return true
    }

    fun buscarPorMotivo(motivo: String): List<Reserva> = repository.buscarPorMotivo(motivo).filter(filtroDeVisiveis())
}
