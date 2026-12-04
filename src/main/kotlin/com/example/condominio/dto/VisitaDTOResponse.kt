package com.example.condominio.dto

import com.example.condominio.model.StatusVisita
import com.fasterxml.jackson.annotation.JsonInclude
import java.time.Instant

data class VisitaDTOResponse(
    val id: Long,
    val condominioId: Long,
    val visitante: PessoaVisitanteDTOResponse,
    val nome: String,
    val apartamentoId: Long,
    val bloco: String,
    val numero: Int,
    val unidade: String,
    val autorizadoPor: String,
    val inicioPrevisto: Instant,
    val fimPrevisto: Instant,
    val status: StatusVisita,
    @get:JsonInclude(JsonInclude.Include.NON_NULL)
    val codigo: String?,
    val entradaEm: Instant?,
    val saidaEm: Instant?,
    val motivo: String?
)
