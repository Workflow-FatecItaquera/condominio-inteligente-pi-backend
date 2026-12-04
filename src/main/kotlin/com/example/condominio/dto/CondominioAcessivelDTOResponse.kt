package com.example.condominio.dto

data class CondominioAcessivelDTOResponse(
    val id: Long?,
    val nome: String,
    val papeis: List<String>,
    val statusVerificacao: String,
    val bairro: String,
    val cidade: String,
    val uf: String?,
    val fotoUrl: String? = null,
    val fotoVersao: String? = null
)
