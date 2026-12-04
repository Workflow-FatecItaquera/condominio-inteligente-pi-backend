package com.example.condominio.dto

/** Corpo opcional. Autor, condomínio e equipamento vêm da sessão e da rota. */
data class ComandoDTORequest(
    val visitaId: Long? = null
)
