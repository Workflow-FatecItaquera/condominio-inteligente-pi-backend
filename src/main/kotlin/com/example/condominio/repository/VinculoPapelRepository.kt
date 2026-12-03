package com.example.condominio.repository

import com.example.condominio.model.PapelCondominio
import com.example.condominio.model.StatusVinculo
import com.example.condominio.model.VinculoPapel
import org.springframework.data.jpa.repository.JpaRepository

interface VinculoPapelRepository : JpaRepository<VinculoPapel, Long> {
    fun findAllByVinculoId(vinculoId: Long): List<VinculoPapel>
    fun findByVinculoIdAndPapel(vinculoId: Long, papel: PapelCondominio): VinculoPapel?
    fun findAllByVinculoUsuarioIdAndVinculoStatus(usuarioId: Long, status: StatusVinculo): List<VinculoPapel>
    fun findAllByVinculoCondominioIdAndPapelAndVinculoStatus(
        condominioId: Long, papel: PapelCondominio, status: StatusVinculo
    ): List<VinculoPapel>
}
