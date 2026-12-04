package com.example.condominio.repository

import com.example.condominio.model.StatusVinculo
import com.example.condominio.model.VinculoCondominio
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository

interface VinculoCondominioRepository : JpaRepository<VinculoCondominio, Long> {
    /** Base de toda verificação de acesso por condomínio: tudo o que ela lê vem numa única consulta. */
    @EntityGraph(attributePaths = ["usuario", "condominio", "condominio.criadoPor",
        "aprovadoPor", "aprovadoPor.usuario", "aprovadoPor.condominio", "aprovadoPor.condominio.criadoPor"])
    fun findByUsuarioIdAndCondominioId(usuarioId: Long, condominioId: Long): VinculoCondominio?
    fun findByIdAndCondominioId(id: Long, condominioId: Long): VinculoCondominio?
    fun findAllByUsuarioId(usuarioId: Long): List<VinculoCondominio>
    fun findAllByCondominioId(condominioId: Long): List<VinculoCondominio>
    fun findAllByUsuarioIdAndStatus(usuarioId: Long, status: StatusVinculo): List<VinculoCondominio>
    @EntityGraph(attributePaths = ["usuario", "condominio", "condominio.criadoPor",
        "aprovadoPor", "aprovadoPor.usuario", "aprovadoPor.condominio", "aprovadoPor.condominio.criadoPor"])
    fun findAllByCondominioIdIn(condominioIds: Collection<Long>): List<VinculoCondominio>
}
