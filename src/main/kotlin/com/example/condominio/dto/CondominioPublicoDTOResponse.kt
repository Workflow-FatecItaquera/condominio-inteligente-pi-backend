package com.example.condominio.dto

data class CondominioPublicoDTOResponse(
    val id: Long?,
    val nome: String,
    val bairro: String,
    val cidade: String,
    val uf: String?,
    val fotoUrl: String? = null,
    val fotoVersao: String? = null
)
