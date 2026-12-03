
package com.example.condominio.repository

import com.example.condominio.model.Reserva
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import java.time.LocalDateTime

interface ReservaRepository : JpaRepository<Reserva, Long> {

    fun findAllByActiveTrue(): List<Reserva>

    fun findByIdAndActiveTrue(id: Long): Reserva?

    @Query(
        "SELECT COUNT(r) > 0 FROM Reserva r WHERE r.active = true AND r.areaComum.id = :areaId " +
            "AND r.inicio < :fim AND r.fim > :inicio AND r.id <> :ignorar"
    )
    fun existeSobreposicao(
        @Param("areaId") areaId: Long,
        @Param("inicio") inicio: LocalDateTime,
        @Param("fim") fim: LocalDateTime,
        @Param("ignorar") ignorar: Long
    ): Boolean

    @Query(
    """
    SELECT r
    FROM Reserva r
    WHERE r.active = true
    AND LOWER(r.motivo) LIKE LOWER(CONCAT('%', :motivo, '%'))
    """
    )
    
    fun buscarPorMotivo(
        @Param("motivo") motivo: String
    ): List<Reserva>

    @Query("SELECT x FROM Reserva x WHERE x.active = true AND (x.areaComum.condominio.id IN :condominios OR (x.usuario.id = :usuarioId AND x.areaComum.condominio.id IN :visiveis))")
    fun buscarVisiveis(
        @Param("condominios") condominios: Collection<Long>,
        @Param("usuarioId") usuarioId: Long,
        @Param("visiveis") visiveis: Collection<Long>
    ): List<Reserva>
}
