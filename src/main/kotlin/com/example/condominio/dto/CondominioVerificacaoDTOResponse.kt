package com.example.condominio.dto

data class CondominioVerificacaoDTOResponse(
    val id: Long?,
    val nome: String,
    val bairro: String,
    val cidade: String,
    val uf: String?,
    val cnpj: String,
    val solicitante: String?
)
