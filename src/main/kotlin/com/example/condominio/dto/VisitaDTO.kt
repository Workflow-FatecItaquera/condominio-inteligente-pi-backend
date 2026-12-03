package com.example.condominio.dto

import com.example.condominio.model.StatusVisita
import com.fasterxml.jackson.annotation.JsonInclude
import jakarta.validation.constraints.*
import java.time.Instant

data class VisitaDTORequest(
    @field:Positive val visitanteId: Long,
    @field:Positive val apartamentoId: Long,
    val inicioPrevisto: Instant? = null, val fimPrevisto: Instant? = null
)

data class CodigoVisitaRequest(@field:NotBlank @field:Size(max = 32) val codigo: String)
data class MotivoVisitaRequest(@field:Size(max = 255) val motivo: String? = null)
data class PessoaVisitanteDTO(
    val id: Long, val nome: String, val documento: String, val foto: String?,
    val temFoto: Boolean = false, val fotoUrl: String? = null, val fotoVersao: String? = null
)

data class VisitaDTOResponse(
    val id: Long, val condominioId: Long, val visitante: PessoaVisitanteDTO,
    val nome: String, val apartamentoId: Long, val bloco: String, val numero: Int, val unidade: String,
    val autorizadoPor: String, val inicioPrevisto: Instant, val fimPrevisto: Instant,
    val status: StatusVisita,
    @get:JsonInclude(JsonInclude.Include.NON_NULL) val codigo: String?,
    val entradaEm: Instant?, val saidaEm: Instant?, val motivo: String?
)

// Projeção da portaria: apenas dados necessários à conferência visual.
data class VisitaEsperadaDTO(
    val id: Long, val visitanteId: Long, val nome: String, val foto: String?,
    val apartamentoId: Long, val bloco: String, val numero: Int, val unidade: String,
    val autorizadoPor: String, val inicioPrevisto: Instant, val fimPrevisto: Instant,
    val status: StatusVisita, val entradaEm: Instant?, val saidaEm: Instant?,
    val temFoto: Boolean = false, val fotoUrl: String? = null, val fotoVersao: String? = null
)
