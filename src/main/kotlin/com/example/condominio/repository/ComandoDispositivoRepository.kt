package com.example.condominio.repository

import com.example.condominio.model.ComandoDispositivo
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository

interface ComandoDispositivoRepository : JpaRepository<ComandoDispositivo, Long> {
    fun findByIdAndCondominioId(id: Long, condominioId: Long): ComandoDispositivo?
    fun findByCondominioIdAndDispositivoIdOrderBySolicitadoEmDescIdDesc(
        condominioId: Long, dispositivoId: Long, pagina: Pageable
    ): Page<ComandoDispositivo>
}
