package com.example.condominio.mapper

import com.example.condominio.dto.*
import com.example.condominio.model.*
import com.example.condominio.model.StatusVisita.*
import org.springframework.stereotype.Component
import java.time.Instant

@Component
class VisitanteMapper {
    fun toModel(dto: VisitanteDTORequest, autor: VinculoCondominio) = Visitante(
        condominio = autor.condominio, cadastradoPor = autor, nome = dto.nome.trim(),
        documento = dto.documento.trim(), telefone = dto.telefone, email = dto.email, foto = dto.foto
    )

    fun toModel(dto: VisitanteDTORequest, existente: Visitante) = existente.copy(
        nome = dto.nome.trim(), documento = dto.documento.trim(),
        telefone = dto.telefone, email = dto.email, foto = dto.foto
    )

    fun toResponse(
        visitante: Visitante, historico: List<Visita>, agora: Instant, podeEditar: Boolean,
        versaoDaFoto: String? = null
    ): VisitanteDTOResponse {
        val atual = historico.filter { it.status == ENTRADA_REGISTRADA }.maxByOrNull { it.entradaEm!! }
            ?: historico.filter { it.statusEm(agora) in StatusVisita.ANTES_DA_ENTRADA }.minByOrNull { it.inicioPrevisto }
            ?: historico.maxWithOrNull(compareBy<Visita> { it.inicioPrevisto }.thenBy { it.id })
        val situacao = when (atual?.statusEm(agora)) {
            null -> "Cadastrado"
            AUTORIZADA -> "Autorizado"
            LIBERADA_PELA_PORTARIA -> "Liberado"
            ENTRADA_REGISTRADA -> "Entrou"
            FINALIZADA -> "Saiu"
            RECUSADA -> "Recusada"
            CANCELADA, EXPIRADA -> "Cancelada"
        }
        val condominioId = visitante.condominio.id!!
        return VisitanteDTOResponse(visitante.id!!, condominioId, visitante.nome, visitante.documento,
            visitante.telefone, visitante.email, visitante.foto, visitante.active, visitante.dataRegistro,
            situacao, atual?.id, podeEditar,
            temFoto = versaoDaFoto != null,
            fotoUrl = versaoDaFoto?.let { caminhoFotoVisitante(condominioId, visitante.id!!) },
            fotoVersao = versaoDaFoto)
    }
}
