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
    /** O que a sessão pode fazer com este registro. Só orienta a tela: o serviço confere de novo. */
    val podeEditar: Boolean = false,
    val podeExcluir: Boolean = false,
    /** Administração do condomínio: altera status e resposta. */
    val podeGerenciar: Boolean = false
)
