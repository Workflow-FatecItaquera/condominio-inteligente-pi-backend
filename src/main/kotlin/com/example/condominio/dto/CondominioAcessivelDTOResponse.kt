package com.example.condominio.dto

data class CondominioAcessivelDTOResponse(
    val id: Long?,
    val nome: String,
    val papeis: List<String>,
    val statusVerificacao: String
)
