package com.example.condominio.repository

import com.example.condominio.model.Visitante
import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.*

interface VisitanteRepository : JpaRepository<Visitante, Long> {
    fun findByCondominioIdAndDocumento(condominioId: Long, documento: String): Visitante?
    fun findByIdAndCondominioIdAndActiveTrue(id: Long, condominioId: Long): Visitante?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Visitante p where p.id = :id and p.condominio.id = :cid and p.active = true")
    fun bloquear(cid: Long, id: Long): Visitante?

    @Query("""select p from Visitante p where p.condominio.id = :cid and p.active = true
        and (locate(lower(:q), lower(p.nome)) > 0 or locate(lower(:q), lower(p.documento)) > 0 or :q = '')
        and (:inteiro = true or p.cadastradoPor.id = :autor or exists
            (select v.id from Visita v where v.condominio.id = :cid and v.visitante = p
                and v.apartamento.id in :unidades))
        order by p.nome, p.id""")
    fun listar(cid: Long, q: String, inteiro: Boolean, autor: Long, unidades: Set<Long>): List<Visitante>
}
