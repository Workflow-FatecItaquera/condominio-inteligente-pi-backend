package com.example.condominio.dto

import java.time.LocalDateTime

data class VisitanteDTOResponse(
    val id: Long, val condominioId: Long, val nome: String, val documento: String,
    val telefone: String?, val email: String?, val foto: String?, val active: Boolean,
    val dataRegistro: LocalDateTime, val situacao: String, val visitaAtualId: Long?,
    /** Quem cadastrou, a portaria e o síndico podem editar ou arquivar. */
    val podeEditar: Boolean,
    val temFoto: Boolean = false,
    val fotoUrl: String? = null,
    val fotoVersao: String? = null
)
