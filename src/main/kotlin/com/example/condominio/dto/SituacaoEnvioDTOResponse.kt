package com.example.condominio.dto

import com.example.condominio.model.ModoTransporte

data class SituacaoEnvioDTOResponse(
    val transporte: ModoTransporte,
    val disponivel: Boolean,
    val bloqueio: String?
)
