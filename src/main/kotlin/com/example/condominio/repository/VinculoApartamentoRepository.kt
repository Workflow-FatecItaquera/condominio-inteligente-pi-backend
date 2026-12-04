package com.example.condominio.repository

import com.example.condominio.model.StatusVinculo
import com.example.condominio.model.VinculoApartamento
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository

interface VinculoApartamentoRepository : JpaRepository<VinculoApartamento, Long> {
    fun findAllByVinculoId(vinculoId: Long): List<VinculoApartamento>
    fun findAllByVinculoIdAndFimEmIsNull(vinculoId: Long): List<VinculoApartamento>
    @EntityGraph(attributePaths = ["apartamento", "apartamento.condominio", "apartamento.condominio.criadoPor"])
    fun findAllByVinculoIdInAndFimEmIsNull(vinculoIds: Collection<Long>): List<VinculoApartamento>
    fun findByVinculoIdAndApartamentoIdAndFimEmIsNull(vinculoId: Long, apartamentoId: Long): VinculoApartamento?
    fun findAllByApartamentoIdAndFimEmIsNull(apartamentoId: Long): List<VinculoApartamento>
    fun findAllByVinculoUsuarioIdAndVinculoStatusAndFimEmIsNull(
        usuarioId: Long, status: StatusVinculo
    ): List<VinculoApartamento>
}
