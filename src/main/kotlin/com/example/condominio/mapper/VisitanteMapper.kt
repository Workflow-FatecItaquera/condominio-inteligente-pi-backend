package com.example.condominio.mapper

import com.example.condominio.dto.*
import com.example.condominio.model.*
import com.example.condominio.model.StatusVisita.*
import org.springframework.stereotype.Component
import java.time.Instant

@Component
class VisitanteMapper {
    fun toResponse(p: Visitante, historico: List<Visita>, agora: Instant, podeEditar: Boolean): VisitanteDTOResponse {
        // Entrada aberta primeiro; depois a autorização mais próxima e o último histórico visível.
        val atual = historico.filter { it.status == ENTRADA_REGISTRADA }.maxByOrNull { it.entradaEm!! }
            ?: historico.filter { it.statusEm(agora) == AUTORIZADA }.minByOrNull { it.inicioPrevisto }
            ?: historico.maxWithOrNull(compareBy<Visita> { it.inicioPrevisto }.thenBy { it.id })
        val situacao = when (atual?.statusEm(agora)) {
            null -> "Cadastrado"
            AUTORIZADA -> "Autorizado"
            ENTRADA_REGISTRADA -> "Entrou"
            FINALIZADA -> "Saiu"
            CANCELADA, RECUSADA, EXPIRADA -> "Cancelada"
        }
        return VisitanteDTOResponse(p.id!!, p.condominio.id!!, p.nome, p.documento, p.telefone,
            p.email, p.foto, p.active, p.dataRegistro, situacao, atual?.id, podeEditar)
    }
}
