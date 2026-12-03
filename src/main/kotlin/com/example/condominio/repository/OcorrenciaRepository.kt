package com.example.condominio.repository

import com.example.condominio.model.Ocorrencia
import com.example.condominio.model.VisibilidadeOcorrencia
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param

interface OcorrenciaRepository : JpaRepository<Ocorrencia, Long> {
    fun findAllByActiveTrue(): List<Ocorrencia>

    fun findByIdAndActiveTrue(id: Long): Ocorrencia?

    @Query(
        """
        SELECT o
        FROM Ocorrencia o
        WHERE o.active = true
        AND LOWER(o.categoria) LIKE LOWER(CONCAT('%', :categoria, '%'))
        """
    )
    fun buscarPorCategoria(
        @Param("categoria") categoria: String
    ): List<Ocorrencia>

    fun findAllByCondominioIdInAndActiveTrue(condominioIds: Collection<Long>): List<Ocorrencia>
    fun findByIdAndCondominioIdAndActiveTrue(id: Long, condominioId: Long): Ocorrencia?

    fun findAllByCondominioIdAndActiveTrue(condominioId: Long): List<Ocorrencia>

    /** Ocorrências do condomínio escritas pelo vínculo ou com a visibilidade informada. */
    @Query(
        """
        SELECT o
        FROM Ocorrencia o
        WHERE o.active = true
        AND o.condominio.id = :condominioId
        AND (o.autor.id = :vinculoId OR o.visibilidade IN :visibilidades)
        """
    )
    fun findVisiveis(
        @Param("condominioId") condominioId: Long,
        @Param("vinculoId") vinculoId: Long,
        @Param("visibilidades") visibilidades: Collection<VisibilidadeOcorrencia>
    ): List<Ocorrencia>
}
