package com.example.condominio.repository

import com.example.condominio.model.Visita
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.*
import java.time.Instant

interface VisitaRepository : JpaRepository<Visita, Long> {
    fun findByIdAndCondominioId(id: Long, condominioId: Long): Visita?
    fun existsByCondominioIdAndVisitanteIdAndApartamentoIdIn(cid: Long, visitanteId: Long, unidades: Set<Long>): Boolean

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Visita v where v.condominio.id = :cid and v.id = :id")
    fun bloquear(cid: Long, id: Long): Visita?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Visita v where v.condominio.id = :cid and v.codigo = :codigo")
    fun bloquearPorCodigo(cid: Long, codigo: String): Visita?

    @Query("""select v from Visita v where v.condominio.id = :cid
        and (:inteiro = true or v.apartamento.id in :unidades)
        and (:apartamentoId is null or v.apartamento.id = :apartamentoId)
        and (:visitanteId is null or v.visitante.id = :visitanteId)
        and (:de is null or v.fimPrevisto > :de) and (:ate is null or v.inicioPrevisto < :ate)
        order by v.inicioPrevisto, v.id""")
    fun listar(cid: Long, inteiro: Boolean, unidades: Set<Long>, apartamentoId: Long?,
               visitanteId: Long?, de: Instant?, ate: Instant?): List<Visita>

    @Query("""select v from Visita v where v.condominio.id = :cid and v.visitante.id in :pessoas
        and (:inteiro = true or v.apartamento.id in :unidades)""")
    fun historico(cid: Long, pessoas: Collection<Long>, inteiro: Boolean, unidades: Set<Long>): List<Visita>
}
