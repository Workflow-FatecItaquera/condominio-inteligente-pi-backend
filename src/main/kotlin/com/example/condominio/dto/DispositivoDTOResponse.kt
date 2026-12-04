package com.example.condominio.dto

import com.example.condominio.model.StatusAtivacao
import java.time.Instant

data class DispositivoDTOResponse(
    val id: Long,
    val deviceId: String,
    val nome: String,
    val localizacao: String?,
    val areaComumId: Long?,
    val condominioId: Long?,
    val produto: ProdutoIoTDTOResponse?,
    val numeroSerie: String?,
    val statusAtivacao: StatusAtivacao,
    val ativadoEm: Instant?,
    val macAddress: String?,
    val ipAddress: String?,
    val ultimoContatoEm: Instant?,
    val conectividade: String = "DESCONHECIDA",
    val ultimoMovimento: EventoDispositivoDTOResponse? = null
)
