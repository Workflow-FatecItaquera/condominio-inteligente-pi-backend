package com.example.condominio.dto

import com.example.condominio.model.ModoTransporte
import com.example.condominio.model.StatusComando
import com.example.condominio.model.TipoComando
import java.time.Instant

/** Corpo opcional. Autor, condomínio e equipamento vêm da sessão e da rota. */
data class ComandoDTORequest(val visitaId: Long? = null)

data class ComandoDTOResponse(
    val id: Long,
    val dispositivoId: Long,
    val deviceId: String,
    val condominioId: Long,
    val tipo: TipoComando,
    val status: StatusComando,
    val solicitadoPor: String,
    val solicitadoPorVinculoId: Long,
    val visitaId: Long?,
    val solicitadoEm: Instant,
    val enviadoEm: Instant?,
    val expiraEm: Instant,
    val motivoFalha: String?,
    val transporte: ModoTransporte,
    /** Verdadeiro quando nada foi enviado a um equipamento. */
    val simulado: Boolean,
    /** Sempre falso: o firmware não informa se a abertura aconteceu. */
    val confirmacaoFisica: Boolean = false,
    /** Explicação pronta para exibição. */
    val mensagem: String
)
