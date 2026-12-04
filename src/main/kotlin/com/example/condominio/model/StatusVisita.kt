package com.example.condominio.model

enum class StatusVisita {
    /** Agendada pelo morador: aguarda a decisão da portaria. */
    AUTORIZADA,
    /** A portaria conferiu e autorizou; a entrada ainda não aconteceu. */
    LIBERADA_PELA_PORTARIA,
    ENTRADA_REGISTRADA, FINALIZADA, CANCELADA, RECUSADA, EXPIRADA;

    companion object {
        /** Visitas que ainda não passaram pela portaria e vencem com o fim do período. */
        val ANTES_DA_ENTRADA = setOf(AUTORIZADA, LIBERADA_PELA_PORTARIA)
    }
}
