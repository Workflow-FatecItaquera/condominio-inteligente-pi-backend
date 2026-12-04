package com.example.condominio.repository

import com.example.condominio.model.ComandoDispositivo
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import java.time.Instant

interface ComandoDispositivoRepository : JpaRepository<ComandoDispositivo, Long> {
    fun findByIdAndCondominioId(id: Long, condominioId: Long): ComandoDispositivo?
    fun findByCondominioIdAndDispositivoIdAndSolicitadoEmAfter(
        condominioId: Long, dispositivoId: Long, desde: Instant
    ): List<ComandoDispositivo>
    fun findByCondominioIdAndDispositivoIdOrderBySolicitadoEmDescIdDesc(
        condominioId: Long, dispositivoId: Long, pagina: Pageable
    ): Page<ComandoDispositivo>
}
