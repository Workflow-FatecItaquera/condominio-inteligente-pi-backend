package com.example.condominio.dto

import com.example.condominio.model.StatusVisita
import java.time.Instant

/** Projeção da portaria: apenas os dados necessários à conferência visual. */
data class VisitaEsperadaDTOResponse(
    val id: Long,
    val visitanteId: Long,
    val nome: String,
    val foto: String?,
    val apartamentoId: Long,
    val bloco: String,
    val numero: Int,
    val unidade: String,
    val autorizadoPor: String,
    val inicioPrevisto: Instant,
    val fimPrevisto: Instant,
    val status: StatusVisita,
    val entradaEm: Instant?,
    val saidaEm: Instant?,
    val temFoto: Boolean = false,
    val fotoUrl: String? = null,
    val fotoVersao: String? = null
)
