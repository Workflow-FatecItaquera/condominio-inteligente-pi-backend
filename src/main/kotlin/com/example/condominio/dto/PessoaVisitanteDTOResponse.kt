package com.example.condominio.dto

data class PessoaVisitanteDTOResponse(
    val id: Long,
    val nome: String,
    val documento: String,
    val foto: String?,
    val temFoto: Boolean = false,
    val fotoUrl: String? = null,
    val fotoVersao: String? = null
)
