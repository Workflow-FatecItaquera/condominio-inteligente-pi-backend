package com.example.condominio.dto

data class VinculoContaDTOResponse(
    val vinculoId: Long?,
    val condominioId: Long?,
    val condominio: String,
    val apartamentoId: Long?,
    val unidade: String,
    val papeis: List<String>,
    val status: String
)
