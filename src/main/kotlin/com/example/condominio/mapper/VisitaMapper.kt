package com.example.condominio.mapper

import com.example.condominio.dto.*
import com.example.condominio.model.*
import org.springframework.stereotype.Component
import java.time.Instant

@Component
class VisitaMapper {
    fun toModel(
        autor: VinculoCondominio, visitante: Visitante, apartamento: Apartamento,
        inicio: Instant, fim: Instant, codigo: String
    ) = Visita(
        condominio = autor.condominio, visitante = visitante, apartamento = apartamento, autorizadoPor = autor,
        inicioPrevisto = inicio, fimPrevisto = fim, codigo = codigo
    )

    fun toResponse(visita: Visita, agora: Instant, versaoDaFoto: String? = null): VisitaDTOResponse {
        val visitante = visita.visitante
        val apartamento = visita.apartamento
        val condominioId = visita.condominio.id!!
        val pessoa = PessoaVisitanteDTOResponse(
            visitante.id!!, visitante.nome, visitante.documento, visitante.foto,
            temFoto = versaoDaFoto != null,
            fotoUrl = versaoDaFoto?.let { caminhoFotoVisitante(condominioId, visitante.id!!) },
            fotoVersao = versaoDaFoto
        )
        return VisitaDTOResponse(visita.id!!, condominioId, pessoa,
            visitante.nome, apartamento.id!!, apartamento.bloco, apartamento.numero,
            "${apartamento.bloco} ${apartamento.numero}", visita.autorizadoPor.usuario.nome,
            visita.inicioPrevisto, visita.fimPrevisto, visita.statusEm(agora),
            visita.entradaEm, visita.saidaEm, visita.motivo)
    }

    fun toEsperadaResponse(visita: Visita, versaoDaFoto: String? = null): VisitaEsperadaDTOResponse {
        val visitante = visita.visitante
        val apartamento = visita.apartamento
        return VisitaEsperadaDTOResponse(visita.id!!, visitante.id!!, visitante.nome, visitante.foto,
            apartamento.id!!, apartamento.bloco, apartamento.numero,
            "${apartamento.bloco} ${apartamento.numero}", visita.autorizadoPor.usuario.nome,
            visita.inicioPrevisto, visita.fimPrevisto, visita.statusEm(Instant.now()),
            visita.entradaEm, visita.saidaEm,
            temFoto = versaoDaFoto != null,
            fotoUrl = versaoDaFoto?.let { caminhoFotoVisitante(visita.condominio.id!!, visitante.id!!) },
            fotoVersao = versaoDaFoto)
    }
}
