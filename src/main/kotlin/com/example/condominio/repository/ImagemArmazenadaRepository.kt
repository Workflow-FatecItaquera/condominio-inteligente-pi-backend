package com.example.condominio.repository

import com.example.condominio.model.ImagemArmazenada
import com.example.condominio.model.TipoDonoImagem
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query

interface VersaoDeImagem {
    val donoId: Long
    val sha256: String
}

interface ImagemArmazenadaRepository : JpaRepository<ImagemArmazenada, Long> {
    fun findByTipoDonoAndDonoId(tipoDono: TipoDonoImagem, donoId: Long): ImagemArmazenada?

    fun findByCondominioIdAndTipoDonoAndDonoId(condominioId: Long, tipoDono: TipoDonoImagem, donoId: Long): ImagemArmazenada?

    /** Quais dos donos informados possuem imagem e em que versão. Não lê a coluna binária. */
    @Query("""select i.donoId as donoId, i.sha256 as sha256 from ImagemArmazenada i
        where i.condominio.id = :cid and i.tipoDono = :tipo and i.donoId in :donos""")
    fun versoes(cid: Long, tipo: TipoDonoImagem, donos: Collection<Long>): List<VersaoDeImagem>

    /** Como [versoes], para donos de condomínios diferentes ou sem condomínio, já filtrados por quem chama. */
    @Query("""select i.donoId as donoId, i.sha256 as sha256 from ImagemArmazenada i
        where i.tipoDono = :tipo and i.donoId in :donos""")
    fun versoesDe(tipo: TipoDonoImagem, donos: Collection<Long>): List<VersaoDeImagem>
}
