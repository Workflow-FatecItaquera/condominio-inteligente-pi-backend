package com.example.condominio.repository

import com.example.condominio.model.Dispositivo
import com.example.condominio.model.StatusAtivacao
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.Instant

interface DispositivoRepository : JpaRepository<Dispositivo, Long> {
    fun findByIdentificadorExterno(identificadorExterno: String): Dispositivo?
    fun findByIdAndCondominioIdAndActiveTrue(id: Long, condominioId: Long): Dispositivo?
    fun findAllByCondominioIdAndActiveTrueOrderByNome(condominioId: Long): List<Dispositivo>
    fun findAllByOrderByIdentificadorExterno(): List<Dispositivo>
    fun findAllByStatusAtivacaoOrderByIdentificadorExterno(statusAtivacao: StatusAtivacao): List<Dispositivo>
    fun existsByNumeroSerie(numeroSerie: String): Boolean
    fun countByStatusAtivacao(statusAtivacao: StatusAtivacao): Long

    /** Atualiza só o que veio do equipamento, sem disputar a versão com quem edita o cadastro. */
    @Modifying(flushAutomatically = true)
    @Query("update Dispositivo d set d.ultimoContatoEm = :quando, d.macAddress = :mac, d.ipAddress = :ip where d.id = :id")
    fun registrarContato(
        @Param("id") id: Long, @Param("quando") quando: Instant, @Param("mac") mac: String, @Param("ip") ip: String
    )
}
