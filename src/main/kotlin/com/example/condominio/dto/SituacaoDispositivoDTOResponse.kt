package com.example.condominio.dto

import com.example.condominio.model.ModoTransporte

data class SituacaoDispositivoDTOResponse(
    val dispositivo: DispositivoDTOResponse,
    val modoTransporte: ModoTransporte,
    val podeSolicitarAbertura: Boolean,
    /** Por que a abertura não está disponível para quem consultou; nulo quando está. */
    val motivoIndisponibilidade: String?
)
