package com.example.condominio.repository

import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.SolicitacaoIngresso
import com.example.condominio.model.StatusSolicitacao
import org.springframework.data.jpa.repository.JpaRepository

interface SolicitacaoIngressoRepository : JpaRepository<SolicitacaoIngresso, Long> {
    fun findAllByUsuarioId(usuarioId: Long): List<SolicitacaoIngresso>
    fun findAllByCondominioIdIn(condominioIds: Collection<Long>): List<SolicitacaoIngresso>
    fun findAllByStatus(status: StatusSolicitacao): List<SolicitacaoIngresso>
    fun countByUsuarioIdAndStatus(usuarioId: Long, status: StatusSolicitacao): Long
    fun findAllByUsuarioIdAndCondominioIdAndPapelAndStatus(
        usuarioId: Long, condominioId: Long, papel: PapelCondominio, status: StatusSolicitacao
    ): List<SolicitacaoIngresso>
}
