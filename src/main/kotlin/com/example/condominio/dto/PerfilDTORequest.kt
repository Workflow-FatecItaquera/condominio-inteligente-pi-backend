package com.example.condominio.dto

/** Somente os campos pessoais são lidos; papéis e situação enviados no corpo são ignorados. */
data class PerfilDTORequest(
    val nome: String? = null,
    val telefone: String? = null,
    val foto: String? = null,
    val avisosAtivos: String? = null
)
