package com.example.condominio.model

enum class StatusVisita {
    AUTORIZADA,
    LIBERADA_PELA_PORTARIA,
    ENTRADA_REGISTRADA, FINALIZADA, CANCELADA, RECUSADA, EXPIRADA;

    companion object {
        val ANTES_DA_ENTRADA = setOf(AUTORIZADA, LIBERADA_PELA_PORTARIA)
    }
}
