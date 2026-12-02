package com.example.condominio.repository

import com.example.condominio.model.LogMovimento
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.springframework.stereotype.Repository

@Repository
interface LogMovimentoRepository : JpaRepository<LogMovimento, Long> {

    @Query(
        """
        SELECT l
        FROM LogMovimento l
        WHERE l.deviceId = :deviceId
        ORDER BY l.timestamp DESC
        """
    )
    fun findByDeviceIdOrderByTimestampDesc(
        @Param("deviceId") deviceId: String
    ): List<LogMovimento>
}