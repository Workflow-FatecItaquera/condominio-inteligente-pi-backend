package com.example.condominio.dto

import com.example.condominio.model.VisibilidadeOcorrencia
import java.time.LocalDateTime

data class OcorrenciaDTOResponse(
    val id: Long = 0,
    val condominioId: Long = 0,
    val descricao: String = "",
    val categoria: String = "",
    val status: String = "",
    val criadaEm: LocalDateTime = LocalDateTime.now(),
    val active: Boolean = true,
    val visibilidade: VisibilidadeOcorrencia = VisibilidadeOcorrencia.RESTRITA,
    val podeEditar: Boolean = false,
    val podeExcluir: Boolean = false,
    val podeGerenciar: Boolean = false
)
