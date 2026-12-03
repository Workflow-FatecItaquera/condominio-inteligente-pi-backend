package com.example.condominio.dto

import java.time.LocalDateTime

data class VisitanteDTOResponse(
    val id: Long, val condominioId: Long, val nome: String, val documento: String,
    val telefone: String?, val email: String?, val foto: String?, val active: Boolean,
    val dataRegistro: LocalDateTime, val situacao: String, val visitaAtualId: Long?,
    /** Quem cadastrou, a portaria e o síndico podem editar ou arquivar. */
    val podeEditar: Boolean,
    /** `true` se há fotografia binária; baixe em [fotoUrl] com o mesmo `Authorization`. */
    val temFoto: Boolean = false,
    val fotoUrl: String? = null,
    /** Muda a cada substituição: serve para o cliente descartar a cópia anterior. */
    val fotoVersao: String? = null
)
