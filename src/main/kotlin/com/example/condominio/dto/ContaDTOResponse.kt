package com.example.condominio.dto

data class ContaDTOResponse(
    val temFoto: Boolean,
    val fotoUrl: String?,
    val fotoVersao: String?,
    val id: Long,
    val nome: String,
    val email: String,
    val telefone: String?,
    val foto: String?,
    val avisosAtivos: String,
    val condominioId: Long?,
    val condominios: List<CondominioAcessivelDTOResponse>,
    val vinculos: List<VinculoContaDTOResponse>
)
