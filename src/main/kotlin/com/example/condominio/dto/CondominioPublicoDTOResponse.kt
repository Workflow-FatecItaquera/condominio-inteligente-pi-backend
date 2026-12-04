package com.example.condominio.dto

/** Somente identificação: sem CNPJ, contatos ou endereço completo. */
data class CondominioPublicoDTOResponse(
    val id: Long?,
    val nome: String,
    val bairro: String,
    val cidade: String,
    val uf: String?,
    val fotoUrl: String? = null,
    val fotoVersao: String? = null
)
