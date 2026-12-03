package com.example.condominio.repository

import com.example.condominio.model.ImagemArmazenada
import com.example.condominio.model.TipoDonoImagem
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query

interface ImagemArmazenadaRepository : JpaRepository<ImagemArmazenada, Long> {
    fun findByCondominioIdAndTipoDonoAndDonoId(condominioId: Long, tipoDono: TipoDonoImagem, donoId: Long): ImagemArmazenada?

    /** Ids (entre os informados) que possuem imagem. Não lê a coluna binária. */
    @Query("""select i.donoId from ImagemArmazenada i
        where i.condominio.id = :cid and i.tipoDono = :tipo and i.donoId in :donos""")
    fun donosComImagem(cid: Long, tipo: TipoDonoImagem, donos: Collection<Long>): List<Long>
}
