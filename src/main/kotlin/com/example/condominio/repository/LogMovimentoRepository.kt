package com.example.condominio.repository

import com.example.condominio.model.LogMovimento
import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.stereotype.Repository

/** Consultas ordenadas pelo recebimento: a hora do equipamento pode faltar ou estar adiantada. */
@Repository
interface LogMovimentoRepository : JpaRepository<LogMovimento, Long> {

    fun findByCondominioIdInAndActiveTrueOrderByReceivedAtDescIdDesc(condominioIds: Collection<Long>): List<LogMovimento>

    fun findByDeviceIdAndCondominioIdInAndActiveTrueOrderByReceivedAtDescIdDesc(
        deviceId: String, condominioIds: Collection<Long>
    ): List<LogMovimento>

    fun findByCondominioIdAndDispositivoIdAndActiveTrueOrderByReceivedAtDescIdDesc(
        condominioId: Long, dispositivoId: Long, pagina: Pageable
    ): Page<LogMovimento>

    fun findByCondominioIdAndActiveTrueOrderByReceivedAtDescIdDesc(condominioId: Long, pagina: Pageable): Page<LogMovimento>

    fun findFirstByCondominioIdAndDispositivoIdAndEventTypeAndActiveTrueOrderByReceivedAtDescIdDesc(
        condominioId: Long, dispositivoId: Long, eventType: String
    ): LogMovimento?
}
