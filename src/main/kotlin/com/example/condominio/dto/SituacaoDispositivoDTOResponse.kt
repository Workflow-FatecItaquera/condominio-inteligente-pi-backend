package com.example.condominio.dto

import com.example.condominio.model.ModoTransporte

data class SituacaoDispositivoDTOResponse(
    val dispositivo: DispositivoDTOResponse,
    val modoTransporte: ModoTransporte,
    val podeSolicitarAbertura: Boolean,
    val motivoIndisponibilidade: String?
)
