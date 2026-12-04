package com.example.condominio.model

enum class StatusAtivacao {
    /** Apenas visto no MQTT: ninguém autorizou, não pertence a condomínio. */
    PENDENTE,
    DISPONIVEL,
    ATIVADO,
    /** Continua do condomínio, mas não recebe eventos nem comandos até ser reativado. */
    DESATIVADO
}

enum class TipoComando { ABRIR }

/** Não existe "confirmado": o firmware não publica retorno da abertura física. */
enum class StatusComando { SOLICITADO, ENVIADO, FALHOU, EXPIRADO }

/** SIMULADO só aparece em registros antigos. */
enum class ModoTransporte { DESATIVADO, SIMULADO, MQTT }
