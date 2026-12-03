package com.example.condominio.repository

import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.StatusVinculo
import com.example.condominio.model.VinculoPapel
import org.springframework.data.jpa.repository.EntityGraph
import org.springframework.data.jpa.repository.JpaRepository

interface VinculoPapelRepository : JpaRepository<VinculoPapel, Long> {
    fun findAllByVinculoId(vinculoId: Long): List<VinculoPapel>
    fun findByVinculoIdAndPapel(vinculoId: Long, papel: PapelCondominio): VinculoPapel?
    /** Consulta usada em toda verificação de acesso: traz vínculo e condomínio na mesma ida ao banco. */
    @EntityGraph(attributePaths = ["vinculo", "vinculo.usuario", "vinculo.condominio", "vinculo.condominio.criadoPor",
        "vinculo.aprovadoPor", "vinculo.aprovadoPor.usuario", "vinculo.aprovadoPor.condominio"])
    fun findAllByVinculoUsuarioIdAndVinculoStatus(usuarioId: Long, status: StatusVinculo): List<VinculoPapel>
    fun findAllByVinculoCondominioIdAndPapelAndVinculoStatus(
        condominioId: Long, papel: PapelCondominio, status: StatusVinculo
    ): List<VinculoPapel>
}
